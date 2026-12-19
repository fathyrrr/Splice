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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.splice.app.data.repository.UrlNormalizer
import com.splice.app.ui.home.HomeQueueScreen
import com.splice.app.ui.navigation.SpliceRoutes
import com.splice.app.ui.share.ShareCaptureScreen
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceTheme

class MainActivity : ComponentActivity() {

    private var pendingSharedUrl by mutableStateOf<String?>(null)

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
                    color = SpliceColors.Surface
                ) {
                    val navController = rememberNavController()

                    LaunchedEffect(pendingSharedUrl) {
                        val url = pendingSharedUrl
                        if (!url.isNullOrBlank()) {
                            pendingSharedUrl = null
                            navController.navigate(SpliceRoutes.shareCapture(url)) {
                                launchSingleTop = true
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = SpliceRoutes.HOME
                    ) {
                        composable(SpliceRoutes.HOME) {
                            HomeQueueScreen(
                                container = container,
                                onOpenShareCapture = { rawUrl ->
                                    navController.navigate(SpliceRoutes.shareCapture(rawUrl))
                                },
                                onOpenSettings = {
                                    navController.navigate(SpliceRoutes.SETTINGS)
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
                            HomeQueueScreen(
                                container = container,
                                onOpenShareCapture = { rawUrl ->
                                    navController.navigate(SpliceRoutes.shareCapture(rawUrl))
                                },
                                onOpenSettings = {},
                                onOpenSlicer = { _, _, _, _ -> },
                                onOpenPlayer = { _, _, _, _, _ -> }
                            )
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
