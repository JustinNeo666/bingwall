package com.bingwall

import android.app.Application
import android.app.Activity
import android.os.Bundle

class BingWallApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ManualStore.migrateLocalDates(this)
        L10n.init(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                AppForeground.onActivityStarted()
                DailyCacheJobService.onAppForeground(this@BingWallApplication)
            }

            override fun onActivityStopped(activity: Activity) {
                AppForeground.onActivityStopped()
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
