package com.ridecopilot

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

/**
 * Hidden dedicated update screen (not in launcher, not exposed in menus when up to date).
 * Opened via:
 * - Tapping the Android update notification pushed by ConfigSyncJobService / RemoteConfigManager
 * - Tapping the in-app update banner / announcement CTA link (`tafer://update`)
 * - Any external deep link `tafer://update` shared with beta testers
 */
class UpdateActivity : AppCompatActivity() {

    private lateinit var config: ConfigStore
    private lateinit var tvUpdateBadge: TextView
    private lateinit var tvUpdateScreenTitle: TextView
    private lateinit var tvUpdateVersions: TextView
    private lateinit var tvUpdateNotesLabel: TextView
    private lateinit var tvUpdateNotes: TextView
    private lateinit var tvUpdatePreserveNote: TextView
    private lateinit var sectionUpdateProgress: LinearLayout
    private lateinit var tvUpdateProgressStatus: TextView
    private lateinit var progressUpdateDownload: ProgressBar
    private lateinit var tvUpdateError: TextView
    private lateinit var btnStartApkUpdate: Button
    private lateinit var btnUpdateClose: Button

    private var activeUpdate: AppUpdateConfig = AppUpdateConfig()
    private var downloadInProgress: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_update)

        config = ConfigStore(applicationContext)
        tvUpdateBadge = findViewById(R.id.tvUpdateBadge)
        tvUpdateScreenTitle = findViewById(R.id.tvUpdateScreenTitle)
        tvUpdateVersions = findViewById(R.id.tvUpdateVersions)
        tvUpdateNotesLabel = findViewById(R.id.tvUpdateNotesLabel)
        tvUpdateNotes = findViewById(R.id.tvUpdateNotes)
        tvUpdatePreserveNote = findViewById(R.id.tvUpdatePreserveNote)
        sectionUpdateProgress = findViewById(R.id.sectionUpdateProgress)
        tvUpdateProgressStatus = findViewById(R.id.tvUpdateProgressStatus)
        progressUpdateDownload = findViewById(R.id.progressUpdateDownload)
        tvUpdateError = findViewById(R.id.tvUpdateError)
        btnStartApkUpdate = findViewById(R.id.btnStartApkUpdate)
        btnUpdateClose = findViewById(R.id.btnUpdateClose)

        RemoteLogUploader.sendUserActionEvent(
            applicationContext,
            "UpdateScreenOpened",
            mapOf(
                "current_version_code" to BuildConfig.VERSION_CODE,
                "via_deeplink" to (intent?.data?.scheme == "tafer")
            )
        )

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!activeUpdate.forceUpdate && !downloadInProgress) {
                    finish()
                }
            }
        })

        btnUpdateClose.setOnClickListener {
            if (!activeUpdate.forceUpdate && !downloadInProgress) {
                finish()
            }
        }

        btnStartApkUpdate.setOnClickListener {
            if (!InAppUpdateManager.isUpdateAvailable(activeUpdate)) {
                finish()
                return@setOnClickListener
            }
            launchDownload()
        }

        renderUpdateState(RemoteConfigManager.getActiveConfig(applicationContext).appUpdate)

        // Force-refresh remote config so opening via deep link always fetches the latest release metadata
        RemoteConfigManager.forceRefresh(applicationContext, trigger = "update_screen_open") { _, _ ->
            if (!isFinishing && !isDestroyed) {
                runOnUiThread {
                    val fresh = RemoteConfigManager.getActiveConfig(applicationContext).appUpdate
                    renderUpdateState(fresh)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        InAppUpdateManager.resumePendingInstallIfPermitted(this)
        val fresh = RemoteConfigManager.getActiveConfig(applicationContext).appUpdate
        renderUpdateState(fresh)
    }

    private fun renderUpdateState(update: AppUpdateConfig) {
        activeUpdate = update
        val lang = config.appLanguage
        val available = InAppUpdateManager.isUpdateAvailable(update)

        tvUpdatePreserveNote.text = "Your settings, vehicle profile, and ride history are preserved automatically."

        if (available) {
            val newVer = update.latestVersionName.ifBlank { "#${update.latestVersionCode}" }
            tvUpdateBadge.visibility = if (update.forceUpdate) View.VISIBLE else View.GONE
            tvUpdateBadge.text = "Required update"
            tvUpdateBadge.setBackgroundResource(R.drawable.bg_badge_amber)
            tvUpdateBadge.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.verdict_amber_text))
            tvUpdateScreenTitle.text = AppStrings.updateTitle(lang)
            tvUpdateVersions.text = "v${BuildConfig.VERSION_NAME} → v$newVer"
            tvUpdateNotesLabel.text = "What's new"
            tvUpdateNotes.text = update.releaseNotes.ifBlank {
                "New beta build with bug fixes and improvements."
            }
            btnUpdateClose.visibility = if (update.forceUpdate) View.GONE else View.VISIBLE
            btnUpdateClose.text = AppStrings.updateLaterBtn(lang)
            btnStartApkUpdate.isEnabled = !downloadInProgress
            btnStartApkUpdate.text = if (downloadInProgress) {
                "Downloading..."
            } else {
                AppStrings.updateDownloadBtn(lang, newVer)
            }
        } else {
            tvUpdateBadge.visibility = View.GONE
            tvUpdateScreenTitle.text = AppStrings.updateUpToDateTitle(lang)
            tvUpdateVersions.text = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})"
            tvUpdateNotesLabel.text = "Status"
            tvUpdateNotes.text = "You already have the latest Tafer beta installed."
            btnUpdateClose.visibility = View.GONE
            btnStartApkUpdate.isEnabled = true
            btnStartApkUpdate.text = "Back to app"
        }
    }

    private fun launchDownload() {
        downloadInProgress = true
        tvUpdateError.visibility = View.GONE
        sectionUpdateProgress.visibility = View.VISIBLE
        progressUpdateDownload.isIndeterminate = true
        progressUpdateDownload.progress = 0
        tvUpdateProgressStatus.text = "Connecting..."
        btnStartApkUpdate.isEnabled = false
        btnStartApkUpdate.text = "Downloading..."
        btnUpdateClose.visibility = View.GONE

        InAppUpdateManager.downloadAndInstallWithCallbacks(
            activity = this,
            update = activeUpdate,
            onProgress = { percent, statusLabel ->
                if (isFinishing || isDestroyed) return@downloadAndInstallWithCallbacks
                if (percent in 0..100) {
                    progressUpdateDownload.isIndeterminate = false
                    progressUpdateDownload.progress = percent
                } else {
                    progressUpdateDownload.isIndeterminate = true
                }
                tvUpdateProgressStatus.text = statusLabel
            },
            onFinished = { ok, errorMsg ->
                if (isFinishing || isDestroyed) return@downloadAndInstallWithCallbacks
                downloadInProgress = false
                if (ok) {
                    tvUpdateProgressStatus.text = "Download complete — confirm installation ✓"
                    progressUpdateDownload.isIndeterminate = false
                    progressUpdateDownload.progress = 100
                    btnStartApkUpdate.isEnabled = true
                    btnStartApkUpdate.text = "Install again"
                    if (!activeUpdate.forceUpdate) btnUpdateClose.visibility = View.VISIBLE
                } else {
                    sectionUpdateProgress.visibility = View.GONE
                    tvUpdateError.visibility = View.VISIBLE
                    tvUpdateError.text = "Download failed: ${errorMsg ?: "network error"}"
                    renderUpdateState(activeUpdate)
                }
            }
        )
    }

    companion object {
        fun open(context: Context) {
            if (!BuildConfig.ALLOW_SELF_UPDATE) return
            val intent = Intent(context, UpdateActivity::class.java).apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
        }
    }
}
