package com.ridecopilot

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Periodic background sync (every ~15 min, network required, survives reboot).
 * Pulls parser_config.json even when the app is closed so beta announcements
 * reach every tester as a system notification, and flushes the offline log queue.
 */
class ConfigSyncJobService : JobService() {

    override fun onStartJob(params: JobParameters?): Boolean {
        val appCtx = applicationContext
        RemoteConfigManager.forceRefresh(appCtx, trigger = "background_job") { _, _ ->
            BillingManager.syncLicenseStatusAsync(appCtx, force = true) { _ ->
                RemoteLogUploader.flushQueueAsync(appCtx) { _, _ ->
                    runCatching { jobFinished(params, false) }
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true

    companion object {
        private const val JOB_ID = 42_001
        private const val PERIOD_MS = 2 * 60 * 60_000L

        fun schedule(context: Context) {
            val appCtx = context.applicationContext
            val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val existing = scheduler.getPendingJob(JOB_ID)
            if (existing != null && existing.intervalMillis == PERIOD_MS) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(appCtx, ConfigSyncJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(true)
                .setPeriodic(PERIOD_MS)
                .setPersisted(true)
                .build()
            runCatching { scheduler.schedule(job) }
        }
    }
}
