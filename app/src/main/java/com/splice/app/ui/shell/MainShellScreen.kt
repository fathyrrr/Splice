package com.splice.app.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splice.app.data.db.MediaFormat
import com.splice.app.di.AppContainer
import com.splice.app.ui.components.FloatingGlassNavBar
import com.splice.app.ui.components.FloatingNavItem
import com.splice.app.ui.components.GlassIconButton
import com.splice.app.ui.history.HistoryScreen
import com.splice.app.ui.home.CaptureScreen
import com.splice.app.ui.queue.QueueScreen
import com.splice.app.ui.settings.EngineSettingsScreen
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceSpacing
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.ambientObsidianBackground
import com.splice.app.ui.theme.bounceClick
import com.splice.app.ui.theme.glassPanel
import kotlinx.coroutines.launch

object MainTabs {
    const val STUDIO = "tab_studio"
    const val QUEUE = "tab_queue"
    const val HISTORY = "tab_history"
    const val ENGINE = "tab_engine"
}

/**
 * Primary shell hosting the 4 focused monochrome studio tabs,
 * floating glass mini-player dock, and floating glass pill bottom navbar.
 */
@Composable
fun MainShellScreen(
    container: AppContainer,
    initialTab: String = MainTabs.STUDIO,
    onOpenShareCapture: (String) -> Unit,
    onOpenSlicer: (uri: String, title: String, durationMs: Long, format: String) -> Unit,
    onOpenPlayer: (uri: String, title: String, subtitle: String, path: String, isVideo: Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val queueItems by container.queueRepository.activeQueue.collectAsStateWithLifecycle(initialValue = emptyList())
    val historyItems by container.queueRepository.recentHistory.collectAsStateWithLifecycle(initialValue = emptyList())

    var currentTab by rememberSaveable { mutableStateOf(initialTab) }

    val latestCompleted = remember(historyItems) {
        historyItems.firstOrNull { it.succeeded && !it.exportedUri.isNullOrBlank() }
    }

    val navItems = remember(queueItems.size) {
        listOf(
            FloatingNavItem(MainTabs.STUDIO, "Studio", Icons.Outlined.AutoAwesome),
            FloatingNavItem(MainTabs.QUEUE, "Antrean", Icons.Outlined.QueueMusic, badgeCount = queueItems.size),
            FloatingNavItem(MainTabs.HISTORY, "Riwayat", Icons.Outlined.History),
            FloatingNavItem(MainTabs.ENGINE, "Engine", Icons.Outlined.Tune)
        )
    }

    val showMiniDock = latestCompleted != null && currentTab != MainTabs.STUDIO
    val contentBottomPadding = if (showMiniDock) 168 else 104

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = if (showMiniDock) 156.dp else 86.dp, start = 16.dp, end = 16.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = SpliceColors.SurfaceContainerHighest,
                    contentColor = SpliceColors.Primary,
                    shape = CircleShape
                )
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .ambientObsidianBackground()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            // Animated Content Switcher between the 4 studio screens
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    (fadeIn(tween(210)) + scaleIn(initialScale = 0.985f, animationSpec = tween(210)))
                        .togetherWith(fadeOut(tween(150)))
                },
                label = "mainTabTransition",
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                when (tab) {
                    MainTabs.STUDIO -> CaptureScreen(
                        container = container,
                        queueItems = queueItems,
                        historyItems = historyItems,
                        bottomPaddingDp = contentBottomPadding,
                        onShowMessage = showMessage,
                        onOpenShareCapture = onOpenShareCapture,
                        onSwitchToQueue = { currentTab = MainTabs.QUEUE },
                        onSwitchToSettings = { currentTab = MainTabs.ENGINE },
                        onOpenSlicer = onOpenSlicer,
                        onOpenPlayer = onOpenPlayer
                    )
                    MainTabs.QUEUE -> QueueScreen(
                        container = container,
                        queueItems = queueItems,
                        bottomPaddingDp = contentBottomPadding,
                        onShowMessage = showMessage,
                        onGoToCapture = { currentTab = MainTabs.STUDIO }
                    )
                    MainTabs.HISTORY -> HistoryScreen(
                        container = container,
                        historyItems = historyItems,
                        bottomPaddingDp = contentBottomPadding,
                        onShowMessage = showMessage,
                        onOpenSlicer = onOpenSlicer,
                        onOpenPlayer = onOpenPlayer
                    )
                    MainTabs.ENGINE -> EngineSettingsScreen(
                        container = container,
                        showBackButton = false,
                        bottomPaddingDp = contentBottomPadding,
                        onBack = { currentTab = MainTabs.STUDIO }
                    )
                }
            }

            // Bottom Floating Dock (Optional Mini-Player + Floating Glass Pill NavBar)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = SpliceSpacing.PageMargin, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showMiniDock && latestCompleted != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPanel(
                                shape = RoundedCornerShape(20.dp),
                                containerColor = SpliceColors.GlassSurfaceStrong,
                                borderColor = SpliceColors.GlassBorder
                            )
                            .bounceClick {
                                onOpenPlayer(
                                    latestCompleted.exportedUri.orEmpty(),
                                    latestCompleted.title,
                                    "${latestCompleted.platform.displayName} • ${latestCompleted.format.name} ${latestCompleted.qualityLabel}",
                                    latestCompleted.exportedDisplayPath.orEmpty(),
                                    latestCompleted.format == MediaFormat.MP4
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SpliceColors.SecondaryContainer)
                                .border(0.7.dp, SpliceColors.Secondary.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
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
                                text = latestCompleted.exportedDisplayPath.orEmpty(),
                                style = SpliceTypographyTokens.MonoSm,
                                color = SpliceColors.OnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        GlassIconButton(
                            icon = Icons.Outlined.PlayArrow,
                            contentDescription = "Putar pratinjau",
                            tint = SpliceColors.OnPrimary,
                            containerColor = SpliceColors.Primary,
                            sizeDp = 34,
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

                FloatingGlassNavBar(
                    items = navItems,
                    selectedRoute = currentTab,
                    onSelect = { currentTab = it }
                )
            }
        }
    }
}
