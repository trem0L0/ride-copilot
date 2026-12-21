package com.ridecopilot

import android.app.Application

class TaferApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        installCrashHandler()
        RemoteConfigManager.getActiveConfig(applicationContext, foreground = true)
        RemoteLogUploader.flushQueueAsync(applicationContext)
        ConfigSyncJobService.schedule(applicationContext)
    }

    private fun installCrashHandler() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                RemoteLogUploader.enqueueCrashSynchronously(applicationContext, thread, throwable)
            } catch (_: Throwable) {
                // Never interfere with default termination
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }
}
