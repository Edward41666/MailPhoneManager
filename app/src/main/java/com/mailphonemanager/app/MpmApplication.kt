package com.mailphonemanager.app

import android.app.Application
import com.mailphonemanager.app.di.AppContainer

class MpmApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.syncScheduler.ensurePeriodic()
    }
}
