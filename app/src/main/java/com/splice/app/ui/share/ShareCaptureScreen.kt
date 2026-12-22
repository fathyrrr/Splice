package com.splice.app.ui.share

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splice.app.data.db.MediaFormat
import com.splice.app.data.db.OutputQuality
import com.splice.app.data.db.SourcePlatform
import com.splice.app.data.prefs.SpliceSettings
import com.splice.app.data.repository.EnqueueOutcome
import com.splice.app.data.repository.UrlNormalizer
import com.splice.app.di.AppContainer
import com.splice.app.ui.components.GlassIconButton
import com.splice.app.ui.components.GlassSwitchRow
import com.splice.app.ui.components.PrimaryPillButton
import com.splice.app.ui.components.SegmentedPillSelector
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceSpacing
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.ambientObsidianBackground
import com.splice.app.ui.theme.glassPanel
import kotlinx.coroutines.launch
import java.util.Locale

private enum class QuickTrimPreset(val label: String, val endMs: Long?) {
    FULL("Penuh", null),
    FIRST_5M("5 Menit Awal", 5L * 60_000L),
    CUSTOM("1 Menit Awal", 60_000L)
}

@Composable
fun ShareCaptureScreen(
    container: AppContainer,
    initialUrl: String,
    onDismiss: () -> Unit,
    onEnqueued: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val networkStatus by container.connectivityObserver.status.collectAsStateWithLifecycle()
    val settings by container.preferences.settings.collectAsStateWithLifecycle(initialValue = SpliceSettings())

    var urlText by remember(initialUrl) { mutableStateOf(initialUrl) }
    val detectedPlatform = remember(urlText) { detectPlatformQuick(urlText) }

    var selectedFormat by remember { mutableStateOf(MediaFormat.MP3) }
    var selectedQuality by remember { mutableStateOf(OutputQuality.AUDIO_192) }
    var quickTrim by remember { mutableStateOf(QuickTrimPreset.FULL) }
    var queueWhenOffline by remember(settings.autoQueueWhenOffline) {
        mutableStateOf(settings.autoQueueWhenOffline)
    }
    var isSubmitting by remember { mutableStateOf(false) }

    val qualityOptions = remember(selectedFormat) {
        if (selectedFormat == MediaFormat.MP3) {
            listOf(OutputQuality.AUDIO_128, OutputQuality.AUDIO_192, OutputQuality.AUDIO_320)
        } else {
            listOf(OutputQuality.VIDEO_480P, OutputQuality.VIDEO_720P)
        }
    }
    val estDurationMin = if (quickTrim == QuickTrimPreset.FIRST_5M) 5.0 else if (quickTrim == QuickTrimPreset.CUSTOM) 1.0 else 10.0
    val estimatedSizeText = remember(selectedQuality, estDurationMin) {
        val mb = selectedQuality.estimatedMbPerMinute * estDurationMin
        String.format(Locale.US, "~%.1f MB", mb)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .ambientObsidianBackground(SpliceColors.SurfaceDim)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Dimmed background context bar matching Stitch Share Sheet Quick Capture
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpliceSpacing.PageMargin, vertical = SpliceSpacing.GutterMd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        tint = SpliceColors.OnSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Sumber: ${detectedPlatform.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SpliceColors.OnSurfaceVariant
                    )
                }
                Text(
                    text = if (networkStatus.isOnline) networkStatus.transportLabel else "Offline",
                    style = SpliceTypographyTokens.MonoSm,
                    color = if (networkStatus.isOnline) SpliceColors.Success else SpliceColors.Warning
                )
            }

            // Frosted Glass Bottom Sheet
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassPanel(
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        containerColor = SpliceColors.GlassSurfaceStrong,
                        borderColor = SpliceColors.GlassBorderStrong
                    )
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(
                        start = SpliceSpacing.PageMargin,
                        end = SpliceSpacing.PageMargin,
                        top = 10.dp,
                        bottom = SpliceSpacing.GutterXl
                    ),
                verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterMd)
            ) {
                // Drag Handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(SpliceColors.OnSurface.copy(alpha = 0.2f))
                )

                // Sheet Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Konversi Tautan",
                            style = MaterialTheme.typography.headlineMedium,
                            color = SpliceColors.OnSurface
                        )
                        Text(
                            text = "Atur format & kualitas sebelum diproses",
                            style = MaterialTheme.typography.bodySmall,
                            color = SpliceColors.OnSurfaceVariant
                        )
                    }
                    GlassIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Tutup",
                        tint = SpliceColors.OnSurface,
                        containerColor = SpliceColors.GlassPillFill,
                        onClick = onDismiss
                    )
                }

                // Editable URL field
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassPanel(shape = RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        tint = SpliceColors.Secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (urlText.isEmpty()) {
                            Text(
                                text = "https://youtu.be/...",
                                style = SpliceTypographyTokens.MonoSm,
                                color = SpliceColors.OnSurfaceVariant
                            )
                        }
                        BasicTextField(
                            value = urlText,
                            onValueChange = { urlText = it },
                            singleLine = true,
                            textStyle = SpliceTypographyTokens.MonoSm.copy(
                                color = SpliceColors.OnSurface
                            ),
                            cursorBrush = SolidColor(SpliceColors.Secondary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Segmented Format Selector (MP3 / MP4)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Format Output",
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
                            selectedQuality = OutputQuality.defaultFor(format)
                        },
                        iconForOption = { format ->
                            if (format == MediaFormat.MP3) Icons.Outlined.Headphones else Icons.Outlined.Movie
                        }
                    )
                }

                // Quality / Bitrate Pills
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Kualitas & Bitrate",
                            style = MaterialTheme.typography.labelSmall,
                            color = SpliceColors.OnSurfaceVariant
                        )
                        Text(
                            text = estimatedSizeText,
                            style = SpliceTypographyTokens.MonoSm,
                            color = SpliceColors.Secondary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterSm)
                    ) {
                        qualityOptions.forEach { quality ->
                            val isSelected = quality == selectedQuality
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) SpliceColors.GlassPillActive else SpliceColors.GlassSurface
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) SpliceColors.Secondary.copy(alpha = 0.7f) else SpliceColors.GlassBorder,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedQuality = quality },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = quality.label,
                                    style = SpliceTypographyTokens.MonoSm,
                                    color = if (isSelected) SpliceColors.OnSurface else SpliceColors.OnSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Optional Quick Trim Presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Potong Cepat (Opsional)",
                            style = MaterialTheme.typography.labelSmall,
                            color = SpliceColors.OnSurfaceVariant
                        )
                        Text(
                            text = quickTrim.label,
                            style = SpliceTypographyTokens.MonoSm,
                            color = SpliceColors.Secondary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterSm)
                    ) {
                        QuickTrimPreset.entries.forEach { preset ->
                            val isSelected = preset == quickTrim
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) SpliceColors.GlassPillActive else SpliceColors.GlassSurface
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) SpliceColors.GlassBorderStrong else SpliceColors.GlassBorder,
                                        shape = CircleShape
                                    )
                                    .clickable { quickTrim = preset }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) SpliceColors.OnSurface else SpliceColors.OnSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Offline Queue Toggle
                GlassSwitchRow(
                    title = "Antrekan Saat Offline",
                    description = "Proses otomatis begitu koneksi internet tersedia.",
                    checked = queueWhenOffline,
                    onCheckedChange = { queueWhenOffline = it }
                )

                Spacer(modifier = Modifier.height(2.dp))

                // Primary CTA
                PrimaryPillButton(
                    text = if (networkStatus.isOnline) "Mulai Konversi" else "Simpan ke Antrean Offline",
                    leadingIcon = Icons.Outlined.Bolt,
                    enabled = !isSubmitting && urlText.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val cleanUrl = UrlNormalizer.extractFirstUrl(urlText) ?: urlText.trim()
                        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Masukkan tautan valid (http/https).")
                            }
                            return@PrimaryPillButton
                        }
                        if (!networkStatus.isOnline && !queueWhenOffline) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Perangkat offline. Aktifkan 'Antrekan Saat Offline' untuk menahan link.")
                            }
                            return@PrimaryPillButton
                        }
                        isSubmitting = true
                        scope.launch {
                            val cleanPathSegment = cleanUrl
                                .substringBefore('?')
                                .substringBefore('#')
                                .trimEnd('/')
                                .substringAfterLast('/')
                                .take(28)
                                .ifBlank { "Media" }
                            val titleHint = "${detectedPlatform.displayName} • $cleanPathSegment"
                            when (
                                val outcome = container.queueRepository.enqueueJob(
                                    originalUrl = cleanUrl,
                                    title = titleHint,
                                    platform = detectedPlatform,
                                    format = selectedFormat,
                                    quality = selectedQuality,
                                    outputFolderRelative = settings.outputFolder.relativePath,
                                    isOnline = networkStatus.isOnline,
                                    queueWhenOffline = queueWhenOffline,
                                    trimStartMs = if (quickTrim.endMs != null) 0L else null,
                                    trimEndMs = quickTrim.endMs
                                )
                            ) {
                                is EnqueueOutcome.Enqueued -> {
                                    if (networkStatus.isOnline) {
                                        container.queueScheduler.enqueueJob(
                                            outcome.item.id,
                                            wifiOnly = settings.wifiOnlyQueue
                                        )
                                    }
                                    onEnqueued()
                                }

                                is EnqueueOutcome.DuplicateSkipped -> {
                                    isSubmitting = false
                                    snackbarHostState.showSnackbar("Tautan dengan format ini sudah ada di antrean.")
                                }
                            }
                        }
                    }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp)
        )
    }
}

private fun detectPlatformQuick(url: String): SourcePlatform {
    val lower = url.lowercase()
    return when {
        "youtube.com" in lower || "youtu.be" in lower -> SourcePlatform.YOUTUBE
        "tiktok.com" in lower -> SourcePlatform.TIKTOK
        "instagram.com" in lower -> SourcePlatform.INSTAGRAM
        "facebook.com" in lower || "fb.watch" in lower || "fb.com" in lower -> SourcePlatform.FACEBOOK
        else -> SourcePlatform.GENERIC
    }
}
