package com.seve.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SeveApplication : Application() {
    override fun onCreate() {
        super.onCreate()
    }
}
