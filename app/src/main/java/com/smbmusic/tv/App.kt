package com.smbmusic.tv

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashCatcher.install(this)
    }
}
