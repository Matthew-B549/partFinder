package com.partfinder.app

import android.app.Application
import com.partfinder.app.di.AppContainer

class PartFinderApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
