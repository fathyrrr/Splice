package com.splice.app.ui.player

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.splice.app.ui.components.GlassIconButton
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceSpacing
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.ambientObsidianBackground
import com.splice.app.ui.theme.bounceClick
import com.splice.app.ui.theme.glassPanel
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Lightweight Media3 (ExoPlayer) preview player strictly for before/after export verification.
 * No library/vault or playlist features.
 */
@Composable
fun PreviewPlayerScreen(
    mediaUriString: String,
    title: String,
    subtitle: String,
    displayPath: String,
    isVideo: Boolean,
    onBack: () -> Unit,
    onOpenSlicer: (durationMs: Long) -> Unit
) {
    val context = LocalContext.current
    val mediaUri = remember(mediaUriString) { Uri.parse(mediaUriString) }

    val exoPlayer = remember(mediaUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(mediaUri))
            prepare()
            playWhenReady = true
        }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var currentMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var repeatOn by remember { mutableStateOf(false) }

    val speeds = remember { listOf(1.0f, 1.25f, 1.5f, 2.0f) }
    var speedIdx by remember { mutableIntStateOf(0) }
    var sliderPos by remember { mutableFloatStateOf(0f) }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            isPlaying = exoPlayer.isPlaying
            currentMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            sliderPos = if (durationMs > 0L) currentMs.toFloat() / durationMs.toFloat() else 0f
            delay(180L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .ambientObsidianBackground()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(bottom = SpliceSpacing.GutterXl),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Minimalist Ghost Top Bar matching Stitch Mini & Full Player
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpliceSpacing.PageMargin, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            GlassIconButton(
                icon = Icons.Outlined.KeyboardArrowDown,
                contentDescription = "Ciutkan",
                tint = SpliceColors.OnSurface,
                onClick = onBack
            )
            Text(
                text = if (isVideo) "PRATINJAU MP4" else "PRATINJAU MP3",
                style = SpliceTypographyTokens.MonoSm,
                color = SpliceColors.OnSurfaceVariant
            )
            GlassIconButton(
                icon = Icons.Outlined.ContentCut,
                contentDescription = "Potong segmen ini",
                tint = SpliceColors.OnSurface,
                onClick = { onOpenSlicer(durationMs) }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = SpliceSpacing.PageMargin),
            verticalArrangement = Arrangement.Center
        ) {
            // Preview Surface (Video PlayerView or Audio Cover Card)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(256.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, SpliceColors.GlassBorder, RoundedCornerShape(24.dp))
                    .background(SpliceColors.SurfaceContainerLowest),
                contentAlignment = Alignment.Center
            ) {
                if (isVideo) {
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
                    val pulseTransition = rememberInfiniteTransition(label = "audioRing")
                    val ringScale by pulseTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = if (isPlaying) 1.18f else 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1400),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "ringScale"
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(120.dp)
                                    .graphicsLayer {
                                        scaleX = ringScale
                                        scaleY = ringScale
                                    }
                                    .clip(CircleShape)
                                    .border(
                                        1.dp,
                                        SpliceColors.Secondary.copy(alpha = if (isPlaying) 0.28f else 0.1f),
                                        CircleShape
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .size(86.dp)
                                    .glassPanel(
                                        shape = CircleShape,
                                        containerColor = SpliceColors.SecondaryContainer,
                                        borderColor = SpliceColors.Secondary.copy(alpha = 0.45f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Headphones,
                                    contentDescription = null,
                                    tint = SpliceColors.Secondary,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }
                        Text(
                            text = if (isPlaying) "SEDANG DIPUTAR · MEDIA3" else "DIJEDA · MEDIA3",
                            style = SpliceTypographyTokens.MonoSm,
                            color = SpliceColors.OnSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(SpliceSpacing.GutterXl))

            // Title & Source Metadata
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.displayMedium,
                    color = SpliceColors.OnSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SpliceColors.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(SpliceSpacing.GutterLg))

            // Seek Bar
            Column {
                Slider(
                    value = sliderPos.coerceIn(0f, 1f),
                    onValueChange = { frac ->
                        sliderPos = frac
                        if (durationMs > 0L) {
                            exoPlayer.seekTo((durationMs * frac).toLong())
                        }
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = SpliceColors.Secondary,
                        activeTrackColor = SpliceColors.Secondary,
                        inactiveTrackColor = SpliceColors.OnSurface.copy(alpha = 0.14f)
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTime(currentMs),
                        style = SpliceTypographyTokens.MonoSm,
                        color = SpliceColors.OnSurfaceVariant
                    )
                    Text(
                        text = formatTime(durationMs),
                        style = SpliceTypographyTokens.MonoSm,
                        color = SpliceColors.OnSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpliceSpacing.GutterLg))

            // Borderless Minimalist Playback Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            speedIdx = (speedIdx + 1) % speeds.size
                            exoPlayer.setPlaybackSpeed(speeds[speedIdx])
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "${speeds[speedIdx]}x",
                        style = SpliceTypographyTokens.MonoSm,
                        color = SpliceColors.OnSurfaceVariant
                    )
                }

                GlassIconButton(
                    icon = Icons.Outlined.Replay10,
                    contentDescription = "Mundur 10 detik",
                    tint = SpliceColors.OnSurface,
                    sizeDp = 44,
                    onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) }
                )

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(SpliceColors.Primary)
                        .bounceClick(pressedScale = 0.91f) {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = "Putar atau jeda",
                        tint = SpliceColors.OnPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                GlassIconButton(
                    icon = Icons.Outlined.Forward10,
                    contentDescription = "Maju 10 detik",
                    tint = SpliceColors.OnSurface,
                    sizeDp = 44,
                    onClick = {
                        val next = exoPlayer.currentPosition + 10_000L
                        exoPlayer.seekTo(if (durationMs > 0L) next.coerceAtMost(durationMs) else next)
                    }
                )

                GlassIconButton(
                    icon = Icons.Outlined.Repeat,
                    contentDescription = "Ulangi",
                    tint = if (repeatOn) SpliceColors.Secondary else SpliceColors.OnSurfaceVariant,
                    sizeDp = 44,
                    onClick = {
                        repeatOn = !repeatOn
                        exoPlayer.repeatMode = if (repeatOn) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                    }
                )
            }

            Spacer(modifier = Modifier.height(SpliceSpacing.GutterXl))

            // Frosted Glass File Action Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassPanel(shape = RoundedCornerShape(16.dp))
                    .padding(SpliceSpacing.GutterMd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Berkas Siap Dibagikan",
                        style = MaterialTheme.typography.titleSmall,
                        color = SpliceColors.OnSurface
                    )
                    Text(
                        text = displayPath.ifBlank { mediaUriString },
                        style = SpliceTypographyTokens.MonoSm,
                        color = SpliceColors.OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(SpliceColors.GlassPillActive)
                        .border(1.dp, SpliceColors.GlassBorderStrong, CircleShape)
                        .clickable {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = if (isVideo) "video/mp4" else "audio/mpeg"
                                putExtra(Intent.EXTRA_STREAM, mediaUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "Bagikan media"))
                            }
                        }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        tint = SpliceColors.OnSurface,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Bagikan",
                        style = MaterialTheme.typography.labelSmall,
                        color = SpliceColors.OnSurface
                    )
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L)
}
