package com.splice.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.splice.app.data.repository.UrlNormalizer
import com.splice.app.ui.navigation.SpliceRoutes
import com.splice.app.ui.player.PreviewPlayerScreen
import com.splice.app.ui.settings.EngineSettingsScreen
import com.splice.app.ui.share.ShareCaptureScreen
import com.splice.app.ui.shell.MainShellScreen
import com.splice.app.ui.slicer.ClipSlicerScreen
import com.splice.app.ui.splash.SpliceSplashScreen
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceTheme

class MainActivity : ComponentActivity() {

    private var pendingSharedUrl by mutableStateOf<String?>(null)
    private var launchedViaShare by mutableStateOf(false)

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* best-effort */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        maybeRequestNotificationPermission()
        handleIncomingIntent(intent)

        val container = (application as SpliceApplication).container

        setContent {
            SpliceTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = SpliceColors.Background
                ) {
                    val navController = rememberNavController()
                    var showSplash by remember { mutableStateOf(!launchedViaShare) }

                    LaunchedEffect(pendingSharedUrl) {
                        val url = pendingSharedUrl
                        if (!url.isNullOrBlank()) {
                            pendingSharedUrl = null
                            showSplash = false
                            navController.navigate(SpliceRoutes.shareCapture(url)) {
                                launchSingleTop = true
                            }
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = SpliceRoutes.HOME,
                            enterTransition = {
                                fadeIn(tween(240)) + slideInHorizontally(tween(260)) { it / 10 }
                            },
                            exitTransition = { fadeOut(tween(180)) },
                            popEnterTransition = { fadeIn(tween(200)) },
                            popExitTransition = {
                                fadeOut(tween(180)) + slideOutHorizontally(tween(240)) { it / 10 }
                            }
                        ) {
                            composable(SpliceRoutes.HOME) {
                                MainShellScreen(
                                    container = container,
                                    onOpenShareCapture = { rawUrl ->
                                        navController.navigate(SpliceRoutes.shareCapture(rawUrl))
                                    },
                                    onOpenSlicer = { uri, title, durationMs, format ->
                                        navController.navigate(
                                            SpliceRoutes.slicer(uri, title, durationMs, format)
                                        )
                                    },
                                    onOpenPlayer = { uri, title, subtitle, path, isVideo ->
                                        navController.navigate(
                                            SpliceRoutes.player(uri, title, subtitle, path, isVideo)
                                        )
                                    }
                                )
                            }

                            composable(
                                route = SpliceRoutes.SHARE_CAPTURE,
                                arguments = listOf(
                                    navArgument("url") {
                                        type = NavType.StringType
                                        defaultValue = ""
                                    }
                                )
                            ) { entry ->
                                val rawUrl = entry.arguments?.getString("url").orEmpty()
                                ShareCaptureScreen(
                                    container = container,
                                    initialUrl = rawUrl,
                                    onDismiss = { navController.popBackStack() },
                                    onEnqueued = {
                                        navController.popBackStack(SpliceRoutes.HOME, inclusive = false)
                                    }
                                )
                            }

                            composable(SpliceRoutes.SETTINGS) {
                                EngineSettingsScreen(
                                    container = container,
                                    showBackButton = true,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(
                                route = SpliceRoutes.SLICER,
                                arguments = listOf(
                                    navArgument("sourceUri") { type = NavType.StringType; defaultValue = "" },
                                    navArgument("title") { type = NavType.StringType; defaultValue = "Media" },
                                    navArgument("durationMs") { type = NavType.LongType; defaultValue = 0L },
                                    navArgument("format") { type = NavType.StringType; defaultValue = "MP3" }
                                )
                            ) { entry ->
                                ClipSlicerScreen(
                                    container = container,
                                    sourceUriString = entry.arguments?.getString("sourceUri").orEmpty(),
                                    initialTitle = entry.arguments?.getString("title").orEmpty(),
                                    initialDurationMs = entry.arguments?.getLong("durationMs") ?: 0L,
                                    initialFormatName = entry.arguments?.getString("format") ?: "MP3",
                                    onBack = { navController.popBackStack() },
                                    onExported = {
                                        navController.popBackStack(SpliceRoutes.HOME, inclusive = false)
                                    }
                                )
                            }

                            composable(
                                route = SpliceRoutes.PLAYER,
                                arguments = listOf(
                                    navArgument("uri") { type = NavType.StringType; defaultValue = "" },
                                    navArgument("title") { type = NavType.StringType; defaultValue = "Pratinjau" },
                                    navArgument("subtitle") { type = NavType.StringType; defaultValue = "" },
                                    navArgument("path") { type = NavType.StringType; defaultValue = "" },
                                    navArgument("isVideo") { type = NavType.BoolType; defaultValue = false }
                                )
                            ) { entry ->
                                val mediaUri = entry.arguments?.getString("uri").orEmpty()
                                val mediaTitle = entry.arguments?.getString("title").orEmpty()
                                val mediaSubtitle = entry.arguments?.getString("subtitle").orEmpty()
                                val mediaPath = entry.arguments?.getString("path").orEmpty()
                                val isVideo = entry.arguments?.getBoolean("isVideo") ?: false

                                PreviewPlayerScreen(
                                    mediaUriString = mediaUri,
                                    title = mediaTitle,
                                    subtitle = mediaSubtitle,
                                    displayPath = mediaPath,
                                    isVideo = isVideo,
                                    onBack = { navController.popBackStack() },
                                    onOpenSlicer = { durMs ->
                                        navController.navigate(
                                            SpliceRoutes.slicer(
                                                sourceUri = mediaUri,
                                                title = mediaTitle,
                                                durationMs = durMs,
                                                format = if (isVideo) "MP4" else "MP3"
                                            )
                                        )
                                    }
                                )
                            }
                        }

                        // Cold-launch animated Splice studio splash screen
                        if (showSplash) {
                            SpliceSplashScreen(onFinished = { showSplash = false })
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            val extractedUrl = UrlNormalizer.extractFirstUrl(sharedText) ?: sharedText.trim()
            if (extractedUrl.isNotBlank()) {
                launchedViaShare = true
                pendingSharedUrl = extractedUrl
            }
        }
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
