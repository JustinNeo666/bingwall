package com.bingwall

import android.app.Application

class BingWallApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        L10n.init(this)
    }
}
