package com.bingwall

import java.util.concurrent.atomic.AtomicInteger

/** Tracks whether one of this app's own activities is actually in the foreground. */
object AppForeground {
    private val startedActivities = AtomicInteger(0)

    @JvmStatic
    fun isAppInForeground(): Boolean = startedActivities.get() > 0

    @JvmStatic
    fun onActivityStarted() {
        startedActivities.incrementAndGet()
    }

    @JvmStatic
    fun onActivityStopped() {
        val value = startedActivities.decrementAndGet()
        if (value < 0) {
            startedActivities.set(0)
        }
    }
}
