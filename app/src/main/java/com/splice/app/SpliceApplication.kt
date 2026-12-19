package com.splice.app

import android.app.Application
import com.splice.app.di.AppContainer
import com.splice.app.worker.NotificationHelper

class SpliceApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        container = AppContainer(this)
    }
}
