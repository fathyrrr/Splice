package com.splice.app.ui.settings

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splice.app.BuildConfig
import com.splice.app.data.prefs.OutputFolderPreset
import com.splice.app.data.prefs.SourceRuleMode
import com.splice.app.data.prefs.SpliceSettings
import com.splice.app.di.AppContainer
import com.splice.app.engine.adapter.AdapterHealth
import com.splice.app.engine.ytdlp.EngineInitState
import com.splice.app.engine.ytdlp.EngineUpdateResult
import com.splice.app.ui.components.GlassIconButton
import com.splice.app.ui.components.GlassSectionCard
import com.splice.app.ui.components.GlassSwitchRow
import com.splice.app.ui.components.GlassTopBar
import com.splice.app.ui.components.SectionHeaderRow
import com.splice.app.ui.components.StatusBadgePill
import com.splice.app.ui.components.StatusDot
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceSpacing
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.ambientObsidianBackground
import com.splice.app.ui.theme.bounceClick
import com.splice.app.ui.theme.glassPanel
import kotlinx.coroutines.launch

@Composable
fun EngineSettingsScreen(
    container: AppContainer,
    showBackButton: Boolean = true,
    bottomPaddingDp: Int = 28,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by container.preferences.settings.collectAsStateWithLifecycle(initialValue = SpliceSettings())
    val storageStatus = remember { container.storageGuard.check() }
    val adapterStatuses = remember { container.adapterRegistry.allStatuses() }
    val engineState by container.ytDlpEngine.initState.collectAsStateWithLifecycle()
    val engineVersion by container.ytDlpEngine.engineVersion.collectAsStateWithLifecycle()
    var isUpdatingEngine by remember { mutableStateOf(false) }

    val bodyModifier = if (showBackButton) {
        Modifier
            .fillMaxSize()
            .ambientObsidianBackground()
            .statusBarsPadding()
    } else {
        Modifier.fillMaxSize()
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = bodyModifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            GlassTopBar(
                leading = {
                    if (showBackButton) {
                        GlassIconButton(
                            icon = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali",
                            tint = SpliceColors.OnSurface,
                            containerColor = SpliceColors.GlassPillFill,
                            onClick = onBack
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Engine",
                            style = MaterialTheme.typography.headlineLarge,
                            color = SpliceColors.Primary
                        )
                        Text(
                            text = "Mesin konversi, folder ekspor & aturan",
                            style = MaterialTheme.typography.bodySmall,
                            color = SpliceColors.OnSurfaceVariant
                        )
                    }
                },
                actions = {
                    StatusBadgePill(
                        label = "v${BuildConfig.VERSION_NAME.substringBefore('-')}",
                        dotColor = SpliceColors.Secondary
                    )
                }
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (showBackButton) Modifier.navigationBarsPadding() else Modifier),
                contentPadding = PaddingValues(
                    start = SpliceSpacing.PageMargin,
                    end = SpliceSpacing.PageMargin,
                    top = 4.dp,
                    bottom = bottomPaddingDp.dp
                ),
                verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterLg)
            ) {
                // ENGINE STATUS HERO CARD
                item {
                    val dotColor = when (engineState) {
                        EngineInitState.READY -> SpliceColors.Success
                        EngineInitState.INITIALIZING -> SpliceColors.Secondary
                        EngineInitState.ERROR -> SpliceColors.Error
                        EngineInitState.IDLE -> SpliceColors.Outline
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPanel(
                                shape = RoundedCornerShape(26.dp),
                                containerColor = SpliceColors.GlassSurfaceElevated,
                                borderColor = SpliceColors.GlassBorderStrong
                            )
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(SpliceColors.GlassPillFill)
                                        .border(0.8.dp, SpliceColors.GlassBorder, RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Memory,
                                        contentDescription = null,
                                        tint = SpliceColors.Primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Hybrid Media Engine",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SpliceColors.Primary
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        StatusDot(color = dotColor, pulsing = engineState == EngineInitState.INITIALIZING)
                                        Text(
                                            text = if (!engineVersion.isNullOrBlank()) {
                                                "yt-dlp v$engineVersion · ${engineState.label}"
                                            } else {
                                                "FFmpeg Lite · ${engineState.label}"
                                            },
                                            style = SpliceTypographyTokens.MonoSm,
                                            color = dotColor
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .background(SpliceColors.Primary)
                                    .bounceClick(enabled = !isUpdatingEngine) {
                                        isUpdatingEngine = true
                                        scope.launch {
                                            val res = container.ytDlpEngine.updateEngine()
                                            isUpdatingEngine = false
                                            val msg = when (res) {
                                                is EngineUpdateResult.Updated ->
                                                    "Engine diperbarui ke v${res.version}"
                                                is EngineUpdateResult.AlreadyLatest ->
                                                    "Engine sudah terbaru (v${res.version})"
                                                is EngineUpdateResult.Failed ->
                                                    "Gagal update: ${res.message}"
                                            }
                                            snackbarHostState.showSnackbar(msg)
                                        }
                                    }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isUpdatingEngine) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = SpliceColors.OnPrimary
                                    )
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = null,
                                            tint = SpliceColors.OnPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Update",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = SpliceColors.OnPrimary
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = SpliceColors.GlassBorder, thickness = 0.8.dp)

                        // Sub-engine badges
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MiniEngineChip("NewPipe YT", "Aktif", SpliceColors.Success, Modifier.weight(1f))
                            MiniEngineChip("FFmpeg Lite", "MP3/MP4", SpliceColors.Secondary, Modifier.weight(1f))
                            MiniEngineChip("arm64", "Optimized", SpliceColors.Primary, Modifier.weight(1f))
                        }
                    }
                }

                // OUTPUT FOLDER & STORAGE GUARD
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeaderRow(
                            title = "Folder Output & Storage",
                            trailing = storageStatus.formattedAvailable
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .glassPanel(shape = RoundedCornerShape(20.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "/Internal/${settings.outputFolder.relativePath}",
                                style = SpliceTypographyTokens.MonoMd,
                                color = SpliceColors.Primary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutputFolderPreset.entries.forEach { preset ->
                                    val active = preset == settings.outputFolder
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .clip(CircleShape)
                                            .background(if (active) SpliceColors.Primary else SpliceColors.GlassPillFill)
                                            .border(
                                                0.7.dp,
                                                if (active) Color.Transparent else SpliceColors.GlassBorder,
                                                CircleShape
                                            )
                                            .bounceClick(pressedScale = 0.94f) {
                                                scope.launch {
                                                    container.preferences.setOutputFolder(preset)
                                                    snackbarHostState.showSnackbar("Folder diubah ke ${preset.relativePath}")
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = preset.relativePath.substringBefore('/'),
                                            style = SpliceTypographyTokens.MonoSm.copy(
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (active) SpliceColors.OnPrimary else SpliceColors.OnSurfaceVariant
                                        )
                                    }
                                }
                            }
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
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeaderRow(title = "Aturan Default per Sumber")
                        GlassSectionCard {
                            SourceRuleRow(
                                source = "YouTube",
                                rule = settings.youtubeRule,
                                onClick = { scope.launch { container.preferences.cycleYouTubeRule(settings.youtubeRule) } }
                            )
                            HorizontalDivider(color = SpliceColors.GlassBorder, thickness = 0.8.dp)
                            SourceRuleRow(
                                source = "Instagram Reels & TikTok",
                                rule = settings.tiktokAndIgRule,
                                onClick = { scope.launch { container.preferences.cycleTikTokIgRule(settings.tiktokAndIgRule) } }
                            )
                            HorizontalDivider(color = SpliceColors.GlassBorder, thickness = 0.8.dp)
                            SourceRuleRow(
                                source = "Facebook & Web Umum",
                                rule = settings.facebookAndGenericRule,
                                onClick = { scope.launch { container.preferences.cycleFbGenericRule(settings.facebookAndGenericRule) } }
                            )
                        }
                    }
                }

                // ADAPTER DIAGNOSTICS
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeaderRow(title = "Diagnostik Adapter")
                        GlassSectionCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                adapterStatuses.forEach { adapter ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = adapter.adapterName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SpliceColors.OnSurfaceVariant
                                        )
                                        val statusColor = when (adapter.health) {
                                            AdapterHealth.READY -> SpliceColors.Success
                                            AdapterHealth.SESSION_MAY_BE_REQUIRED -> SpliceColors.Warning
                                            AdapterHealth.DEGRADED -> SpliceColors.Error
                                        }
                                        Text(
                                            text = adapter.health.label,
                                            style = SpliceTypographyTokens.MonoSm,
                                            color = statusColor
                                        )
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
                            .glassPanel(shape = RoundedCornerShape(20.dp))
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = SpliceColors.Secondary,
                            modifier = Modifier.size(18.dp).padding(top = 2.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Catatan Kepatuhan",
                                style = MaterialTheme.typography.titleSmall,
                                color = SpliceColors.Primary
                            )
                            Text(
                                text = "Splice ditujukan untuk pemrosesan media pribadi atas materi berlisensi bebas, arsip yang diizinkan, atau kebutuhan riset/pembelajaran internal. Tanpa vault atau arsip media internal.",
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
private fun MiniEngineChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x450B0B0F))
            .border(0.7.dp, SpliceColors.GlassBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = SpliceTypographyTokens.MonoSm,
            color = SpliceColors.TextTertiary,
            maxLines = 1
        )
        Text(
            text = value,
            style = SpliceTypographyTokens.MonoSm.copy(fontWeight = FontWeight.SemiBold),
            color = accent,
            maxLines = 1
        )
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
            .bounceClick(pressedScale = 0.98f, onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = source,
                style = MaterialTheme.typography.titleSmall,
                color = SpliceColors.Primary
            )
            Text(
                text = rule.label,
                style = MaterialTheme.typography.bodySmall,
                color = SpliceColors.OnSurfaceVariant
            )
        }
        val tagColor = if (rule == SourceRuleMode.MANUAL) SpliceColors.OnSurfaceVariant else SpliceColors.Secondary
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(SpliceColors.GlassPillFill)
                .border(0.7.dp, SpliceColors.GlassBorder, CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (rule == SourceRuleMode.MANUAL) "Manual" else "Aktif",
                style = SpliceTypographyTokens.MonoSm,
                color = tagColor
            )
        }
    }
}
