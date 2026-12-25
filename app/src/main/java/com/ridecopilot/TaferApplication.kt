package com.ridecopilot

import android.app.Application
import io.sentry.android.core.SentryAndroid

class TaferApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        initSentry()
        installCrashHandler()
        RemoteConfigManager.getActiveConfig(applicationContext, foreground = true)
        BillingManager.syncLicenseStatusAsync(applicationContext)
        RemoteLogUploader.flushQueueAsync(applicationContext)
        ConfigSyncJobService.schedule(applicationContext)
    }

    private fun initSentry() {
        if (BuildConfig.SENTRY_DSN.isBlank()) return
        SentryAndroid.init(this) { options ->
            options.dsn = BuildConfig.SENTRY_DSN
            options.environment = "${BuildConfig.DISTRIBUTION_CHANNEL}-${BuildConfig.BUILD_TYPE}"
            options.release = "${BuildConfig.APPLICATION_ID}@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
            options.isAnrEnabled = true
            options.isSendDefaultPii = false
            options.setBeforeSend { event, _ ->
                event.message?.formatted?.let { msg ->
                    event.message?.formatted = RemoteLogUploader.redactPii(msg)
                }
                event
            }
        }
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
