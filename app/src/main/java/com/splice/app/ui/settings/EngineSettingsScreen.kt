package com.splice.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splice.app.data.prefs.OutputFolderPreset
import com.splice.app.data.prefs.SourceRuleMode
import com.splice.app.data.prefs.SpliceSettings
import com.splice.app.data.repository.EnqueueOutcome
import com.splice.app.di.AppContainer
import com.splice.app.engine.adapter.AdapterHealth
import com.splice.app.engine.ytdlp.EngineInitState
import com.splice.app.engine.ytdlp.EngineUpdateResult
import com.splice.app.ui.components.GlassIconButton
import com.splice.app.ui.components.GlassSectionCard
import com.splice.app.ui.components.GlassSwitchRow
import com.splice.app.ui.components.GlassTopBar
import com.splice.app.ui.components.SectionHeaderRow
import com.splice.app.ui.components.SmallPillActionButton
import com.splice.app.ui.components.StatusDot
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceSpacing
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.ambientObsidianBackground
import com.splice.app.ui.theme.glassPanel
import kotlinx.coroutines.launch

@Composable
fun EngineSettingsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by container.preferences.settings.collectAsStateWithLifecycle(initialValue = SpliceSettings())
    val errorHistory by container.queueRepository.errorHistory.collectAsStateWithLifecycle(initialValue = emptyList())
    val networkStatus by container.connectivityObserver.status.collectAsStateWithLifecycle()
    val storageStatus = remember { container.storageGuard.check() }
    val adapterStatuses = remember { container.adapterRegistry.allStatuses() }
    val engineState by container.ytDlpEngine.initState.collectAsStateWithLifecycle()
    val engineVersion by container.ytDlpEngine.engineVersion.collectAsStateWithLifecycle()
    var isUpdatingEngine by remember { mutableStateOf(false) }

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
                    Column {
                        Text(
                            text = "Pengaturan Engine",
                            style = MaterialTheme.typography.headlineMedium,
                            color = SpliceColors.OnSurface
                        )
                        Text(
                            text = "Folder output, aturan konversi, dan adapter",
                            style = MaterialTheme.typography.bodySmall,
                            color = SpliceColors.OnSurfaceVariant
                        )
                    }
                }
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(
                    horizontal = SpliceSpacing.PageMargin,
                    vertical = SpliceSpacing.GutterLg
                ),
                verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterXl)
            ) {
                // OUTPUT & STORAGE GUARD
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterSm)) {
                        SectionHeaderRow(
                            title = "Output & Kualitas",
                            trailing = storageStatus.formattedAvailable
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .glassPanel(shape = RoundedCornerShape(16.dp))
                                .padding(SpliceSpacing.GutterMd),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Folder Unduhan (MediaStore)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SpliceColors.OnSurfaceVariant
                                )
                                Text(
                                    text = "/Internal/${settings.outputFolder.relativePath}",
                                    style = SpliceTypographyTokens.MonoSm,
                                    color = SpliceColors.OnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            SmallPillActionButton(
                                text = "Ubah",
                                emphasized = true,
                                onClick = {
                                    scope.launch {
                                        val entries = OutputFolderPreset.entries
                                        val next = entries[(settings.outputFolder.ordinal + 1) % entries.size]
                                        container.preferences.setOutputFolder(next)
                                        snackbarHostState.showSnackbar("Folder diubah ke ${next.relativePath}")
                                    }
                                }
                            )
                        }

                        GlassSwitchRow(
                            title = "Batas Kualitas Otomatis",
                            description = "Turunkan ke 480p / 128 kbps saat storage < 2 GB.",
                            checked = settings.autoDowngradeOnLowStorage,
                            onCheckedChange = { enabled ->
                                scope.launch { container.preferences.setAutoDowngradeOnLowStorage(enabled) }
                            }
                        )

                        GlassSwitchRow(
                            title = "Hanya Wi-Fi untuk Antrean",
                            description = "Tunda fetch/unduh saat memakai data seluler.",
                            checked = settings.wifiOnlyQueue,
                            onCheckedChange = { enabled ->
                                scope.launch { container.preferences.setWifiOnlyQueue(enabled) }
                            }
                        )
                    }
                }

                // PER-SOURCE DEFAULT RULES
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterSm)) {
                        SectionHeaderRow(title = "Aturan per Sumber (ketuk untuk ubah)")
                        GlassSectionCard {
                            SourceRuleRow(
                                source = "YouTube",
                                rule = settings.youtubeRule,
                                onClick = {
                                    scope.launch { container.preferences.cycleYouTubeRule(settings.youtubeRule) }
                                }
                            )
                            HorizontalDivider(color = SpliceColors.GlassBorder, thickness = 1.dp)
                            SourceRuleRow(
                                source = "Instagram Reels & TikTok",
                                rule = settings.tiktokAndIgRule,
                                onClick = {
                                    scope.launch { container.preferences.cycleTikTokIgRule(settings.tiktokAndIgRule) }
                                }
                            )
                            HorizontalDivider(color = SpliceColors.GlassBorder, thickness = 1.dp)
                            SourceRuleRow(
                                source = "Facebook & Web Umum",
                                rule = settings.facebookAndGenericRule,
                                onClick = {
                                    scope.launch { container.preferences.cycleFbGenericRule(settings.facebookAndGenericRule) }
                                }
                            )
                        }
                    }
                }

                // ENGINE & ADAPTER DIAGNOSTICS
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterSm)) {
                        SectionHeaderRow(title = "Status Engine & Adapter")
                        GlassSectionCard {
                            Column(
                                modifier = Modifier.padding(SpliceSpacing.GutterMd),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = if (!engineVersion.isNullOrBlank()) {
                                                "yt-dlp v$engineVersion • FFmpeg Lite"
                                            } else {
                                                "yt-dlp + FFmpeg Lite"
                                            },
                                            style = SpliceTypographyTokens.MonoSm,
                                            color = SpliceColors.OnSurface
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            val dotColor = when (engineState) {
                                                EngineInitState.READY -> SpliceColors.Success
                                                EngineInitState.INITIALIZING -> SpliceColors.Secondary
                                                EngineInitState.ERROR -> SpliceColors.Error
                                                EngineInitState.IDLE -> SpliceColors.Outline
                                            }
                                            StatusDot(color = dotColor)
                                            Text(
                                                text = if (isUpdatingEngine) "Memperbarui…" else engineState.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = dotColor
                                            )
                                        }
                                    }
                                    SmallPillActionButton(
                                        text = if (isUpdatingEngine) "Cek…" else "Update",
                                        emphasized = true,
                                        onClick = {
                                            if (isUpdatingEngine) return@SmallPillActionButton
                                            isUpdatingEngine = true
                                            scope.launch {
                                                val res = container.ytDlpEngine.updateEngine()
                                                isUpdatingEngine = false
                                                val msg = when (res) {
                                                    is EngineUpdateResult.Updated ->
                                                        "Engine diperbarui ke v${res.version}"
                                                    is EngineUpdateResult.AlreadyLatest ->
                                                        "Engine sudah versi terbaru (v${res.version})"
                                                    is EngineUpdateResult.Failed ->
                                                        "Gagal update: ${res.message}"
                                                }
                                                snackbarHostState.showSnackbar(msg)
                                            }
                                        }
                                    )
                                }

                                adapterStatuses.forEach { adapter ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = adapter.adapterName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SpliceColors.OnSurfaceVariant
                                            )
                                        }
                                        val statusColor = when (adapter.health) {
                                            AdapterHealth.READY -> SpliceColors.Success
                                            AdapterHealth.SESSION_MAY_BE_REQUIRED -> SpliceColors.Warning
                                            AdapterHealth.DEGRADED -> SpliceColors.Error
                                        }
                                        Text(
                                            text = adapter.health.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ERROR & FALLBACK HISTORY
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterSm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeaderRow(
                                title = "Riwayat Error (${errorHistory.size})",
                                modifier = Modifier.weight(1f)
                            )
                            if (errorHistory.isNotEmpty()) {
                                Text(
                                    text = "Bersihkan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SpliceColors.Error,
                                    modifier = Modifier
                                        .clickable {
                                            scope.launch { container.queueRepository.clearErrorHistory() }
                                        }
                                        .padding(horizontal = 4.dp)
                                )
                            }
                        }

                        if (errorHistory.isEmpty()) {
                            GlassSectionCard {
                                Text(
                                    text = "Belum ada error ekstraksi atau konversi yang tercatat.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SpliceColors.OnSurfaceVariant,
                                    modifier = Modifier.padding(SpliceSpacing.GutterMd)
                                )
                            }
                        } else {
                            GlassSectionCard {
                                errorHistory.forEachIndexed { idx, err ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = SpliceColors.GlassBorder, thickness = 1.dp)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(SpliceSpacing.GutterMd),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "${err.failureReason.shortLabel} • ${err.platform.displayName}",
                                                style = SpliceTypographyTokens.MonoSm,
                                                color = SpliceColors.Error
                                            )
                                            Text(
                                                text = err.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = SpliceColors.OnSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!err.errorLog.isNullOrBlank()) {
                                                Text(
                                                    text = err.errorLog,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SpliceColors.OnSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            SmallPillActionButton(
                                                text = "Salin",
                                                onClick = {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("Splice URL", err.originalUrl))
                                                    scope.launch { snackbarHostState.showSnackbar("Tautan disalin") }
                                                }
                                            )
                                            SmallPillActionButton(
                                                text = "Ulangi",
                                                emphasized = true,
                                                onClick = {
                                                    scope.launch {
                                                        when (
                                                            val res = container.queueRepository.retryFromHistory(
                                                                err,
                                                                settings.outputFolder.relativePath,
                                                                networkStatus.isOnline
                                                            )
                                                        ) {
                                                            is EnqueueOutcome.Enqueued -> {
                                                                if (networkStatus.isOnline) {
                                                                    container.queueScheduler.enqueueJob(
                                                                        res.item.id,
                                                                        settings.wifiOnlyQueue
                                                                    )
                                                                }
                                                                snackbarHostState.showSnackbar("Ditambahkan ulang ke antrean.")
                                                            }
                                                            is EnqueueOutcome.DuplicateSkipped -> {
                                                                snackbarHostState.showSnackbar("Sudah ada di antrean aktif.")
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
                }

                // COMPLIANCE NOTICE
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPanel(shape = RoundedCornerShape(16.dp))
                            .padding(SpliceSpacing.GutterMd),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = SpliceColors.Secondary,
                            modifier = Modifier
                                .size(18.dp)
                                .padding(top = 2.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Catatan Kepatuhan",
                                style = MaterialTheme.typography.titleSmall,
                                color = SpliceColors.OnSurface
                            )
                            Text(
                                text = "Splice ditujukan untuk pemrosesan media pribadi atas materi berlisensi bebas, arsip yang diizinkan, atau riset/pembelajaran internal sesuai ketentuan masing-masing platform. Tidak ada vault/arsip media internal di dalam aplikasi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SpliceColors.OnSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceRuleRow(
    source: String,
    rule: SourceRuleMode,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(SpliceSpacing.GutterMd),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = source,
                style = MaterialTheme.typography.titleSmall,
                color = SpliceColors.OnSurface
            )
            Text(
                text = rule.label,
                style = MaterialTheme.typography.bodySmall,
                color = SpliceColors.OnSurfaceVariant
            )
        }
        val tagColor = if (rule == SourceRuleMode.MANUAL) SpliceColors.OnSurfaceVariant else SpliceColors.Secondary
        val tagText = if (rule == SourceRuleMode.MANUAL) "Manual" else "Aktif"
        Text(
            text = tagText,
            style = SpliceTypographyTokens.MonoSm,
            color = tagColor,
            modifier = Modifier
                .background(SpliceColors.GlassPillFill, CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
