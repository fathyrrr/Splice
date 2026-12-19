package com.splice.app.di

import android.content.Context
import com.splice.app.data.db.SpliceDatabase
import com.splice.app.data.prefs.SplicePreferences
import com.splice.app.data.repository.QueueRepository
import com.splice.app.network.ConnectivityObserver
import com.splice.app.worker.QueueScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Lightweight manual dependency container (no Hilt overhead, fast AGP 9 builds).
 */
class AppContainer(context: Context) {
    val applicationContext: Context = context.applicationContext
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: SpliceDatabase by lazy { SpliceDatabase.getInstance(applicationContext) }
    val preferences: SplicePreferences by lazy { SplicePreferences(applicationContext) }
    val queueRepository: QueueRepository by lazy {
        QueueRepository(database.queueDao(), database.historyDao())
    }
    val connectivityObserver: ConnectivityObserver by lazy {
        ConnectivityObserver(applicationContext, appScope)
    }
    val queueScheduler: QueueScheduler by lazy {
        QueueScheduler(applicationContext, queueRepository)
    }

    init {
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
