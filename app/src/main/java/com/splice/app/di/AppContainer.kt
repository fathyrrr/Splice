package com.splice.app.di

import android.content.Context
import com.splice.app.data.db.SpliceDatabase
import com.splice.app.data.prefs.SplicePreferences
import com.splice.app.data.repository.QueueRepository
import com.splice.app.data.storage.MediaStoreExporter
import com.splice.app.data.storage.StorageGuard
import com.splice.app.engine.adapter.FacebookAdapter
import com.splice.app.engine.adapter.GenericHttpMediaAdapter
import com.splice.app.engine.adapter.InstagramAdapter
import com.splice.app.engine.adapter.SourceAdapterRegistry
import com.splice.app.engine.adapter.TikTokAdapter
import com.splice.app.engine.adapter.YouTubeAdapter
import com.splice.app.engine.processor.HybridMediaProcessor
import com.splice.app.engine.processor.MediaProcessor
import com.splice.app.engine.router.UrlRouter
import com.splice.app.engine.youtube.YouTubeNewPipeEngine
import com.splice.app.engine.ytdlp.YtDlpEngine
import com.splice.app.network.ConnectivityObserver
import com.splice.app.worker.QueueScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Lightweight manual dependency container (no Hilt overhead, fast AGP 9 builds).
 */
class AppContainer(context: Context) {
    val applicationContext: Context = context.applicationContext
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val database: SpliceDatabase by lazy { SpliceDatabase.getInstance(applicationContext) }
    val preferences: SplicePreferences by lazy { SplicePreferences(applicationContext) }
    val queueRepository: QueueRepository by lazy {
        QueueRepository(database.queueDao(), database.historyDao())
    }
    val connectivityObserver: ConnectivityObserver by lazy {
        ConnectivityObserver(applicationContext, appScope)
    }
    val storageGuard: StorageGuard by lazy { StorageGuard(applicationContext) }
    val mediaStoreExporter: MediaStoreExporter by lazy { MediaStoreExporter(applicationContext) }

    val urlRouter: UrlRouter by lazy { UrlRouter(httpClient) }
    val adapterRegistry: SourceAdapterRegistry by lazy {
        SourceAdapterRegistry(
            adapters = listOf(
                YouTubeAdapter(httpClient),
                TikTokAdapter(httpClient),
                InstagramAdapter(httpClient),
                FacebookAdapter(httpClient)
            ),
            fallbackGeneric = GenericHttpMediaAdapter(httpClient)
        )
    }
    val mediaProcessor: MediaProcessor by lazy { HybridMediaProcessor(applicationContext) }
    val ytDlpEngine: YtDlpEngine by lazy { YtDlpEngine(applicationContext) }
    val youTubeEngine: YouTubeNewPipeEngine by lazy {
        YouTubeNewPipeEngine(applicationContext, httpClient)
    }

    val queueScheduler: QueueScheduler by lazy {
        QueueScheduler(applicationContext, queueRepository)
    }

    init {
        // Warm up yt-dlp + lite FFmpeg asynchronously on app startup so first share is fast.
        appScope.launch {
            ytDlpEngine.ensureInitialized()
        }

        // Automatically resume WAITING_OFFLINE jobs as soon as connectivity returns.
        appScope.launch {
            connectivityObserver.status
                .map { it.isOnline to it.isUnmetered }
                .distinctUntilChanged()
                .collect { (isOnline, isUnmetered) ->
                    if (isOnline) {
                        val settings = preferences.settings.first()
                        val allowed = !settings.wifiOnlyQueue || isUnmetered
                        if (allowed) {
                            queueScheduler.recoverOfflineQueue(wifiOnly = settings.wifiOnlyQueue)
                        }
                    }
                }
        }
    }
}
