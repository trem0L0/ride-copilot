package com.ridecopilot

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Native in-app APK updater for direct beta distribution.
 * Zero update UI is shown unless a newer version is published in parser_config.json (`app_update`).
 * When an update is published:
 * - Testers receive a system notification + an in-app banner/popup linking to the hidden [UpdateActivity].
 * - [UpdateActivity] streams the APK into cacheDir/updates/, verifies optional SHA-256,
 *   handles Android 8+ "Install unknown apps" permission with auto-resume, and launches the installer.
 */
object InAppUpdateManager {

    private const val CHANNEL_ID = "ride_copilot_updates"
    private const val UPDATE_NOTIFICATION_ID = 9501
    private const val UPDATES_SUBDIR = "updates"
    private const val APK_FILENAME = "tafer-beta-update.apk"

    private val executor by lazy { Executors.newSingleThreadExecutor() }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    @Volatile
    private var isDownloading: Boolean = false

    @Volatile
    private var activePromptSig: String? = null

    @Volatile
    private var pendingInstallApkPath: String? = null

    @Volatile
    private var pendingInstallVersionName: String? = null

    fun isUpdateAvailable(update: AppUpdateConfig): Boolean =
        BuildConfig.ALLOW_SELF_UPDATE && update.isUpdateAvailable(BuildConfig.VERSION_CODE)

    fun notifyIfUpdateAvailable(context: Context, update: AppUpdateConfig) {
        val appCtx = context.applicationContext
        val config = ConfigStore(appCtx)
        if (!isUpdateAvailable(update)) {
            runCatching { NotificationManagerCompat.from(appCtx).cancel(UPDATE_NOTIFICATION_ID) }
            return
        }

        val sig = update.signature()
        if (sig == config.lastNotifiedUpdateSig) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(appCtx)
        val ver = update.latestVersionName.ifBlank { "v${update.latestVersionCode}" }
        val title = "Tafer $ver update available"
        val notes = update.releaseNotes.ifBlank { "Tap to open the update page." }

        // Tapping the notification opens the hidden UpdateActivity directly
        val launchIntent = Intent(appCtx, UpdateActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            appCtx,
            UPDATE_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(notes)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notes))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(!update.forceUpdate)
            .setOngoing(update.forceUpdate)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(appCtx).notify(UPDATE_NOTIFICATION_ID, notif)
            config.lastNotifiedUpdateSig = sig
            RemoteLogUploader.sendUserActionEvent(
                appCtx,
                "AppUpdateNotified",
                mapOf(
                    "latest_version_code" to update.latestVersionCode,
                    "latest_version_name" to update.latestVersionName,
                    "force_update" to update.forceUpdate
                )
            )
        }
    }

    /**
     * Binds the in-app update banner ONLY when a newer version is actively published.
     * When up to date (or disabled), the banner stays completely GONE.
     */
    fun bindInAppUpdateUi(
        activity: AppCompatActivity,
        update: AppUpdateConfig,
        cardView: LinearLayout,
        titleTv: TextView,
        bodyTv: TextView,
        installBtn: Button,
        allowAutoModal: Boolean = true
    ) {
        val appCtx = activity.applicationContext
        val config = ConfigStore(appCtx)
        val lang = config.appLanguage

        if (!isUpdateAvailable(update)) {
            cardView.visibility = View.GONE
            return
        }

        val ver = update.latestVersionName.ifBlank { "#${update.latestVersionCode}" }
        val notes = update.releaseNotes.ifBlank { "New beta build ready to install." }

        cardView.visibility = View.VISIBLE
        titleTv.text = "${AppStrings.updateTitle(lang)} · v$ver"
        bodyTv.text = notes
        installBtn.text = AppStrings.updateOpenPageBtn(lang)
        installBtn.isEnabled = true
        installBtn.setOnClickListener {
            UpdateActivity.open(activity)
        }

        val sig = update.signature()
        val shouldPrompt = allowAutoModal &&
            (update.forceUpdate || config.lastPromptedUpdateSig != sig) &&
            activePromptSig != sig &&
            !activity.isFinishing &&
            !activity.isDestroyed

        if (shouldPrompt) {
            activePromptSig = sig
            if (!update.forceUpdate) {
                config.lastPromptedUpdateSig = sig
            }
            showUpdatePromptDialog(activity, update)
        }
    }

    fun showUpdatePromptDialog(activity: AppCompatActivity, update: AppUpdateConfig) {
        if (activity.isFinishing || activity.isDestroyed) return
        val appCtx = activity.applicationContext
        val lang = ConfigStore(appCtx).appLanguage
        val ver = update.latestVersionName.ifBlank { "#${update.latestVersionCode}" }
        val title = "Tafer v$ver update"
        val notes = update.releaseNotes.ifBlank {
            "A new beta version is available. Open the update page to install it."
        }

        RemoteLogUploader.sendUserActionEvent(
            appCtx,
            "AppUpdatePrompted",
            mapOf(
                "current_version_code" to BuildConfig.VERSION_CODE,
                "latest_version_code" to update.latestVersionCode,
                "latest_version_name" to ver,
                "force_update" to update.forceUpdate
            )
        )

        val builder = AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(notes)
            .setCancelable(!update.forceUpdate)
            .setPositiveButton(AppStrings.updateOpenPageBtn(lang)) { d, _ ->
                d.dismiss()
                UpdateActivity.open(activity)
            }
            .setOnDismissListener {
                if (activePromptSig == update.signature()) activePromptSig = null
            }

        if (!update.forceUpdate) {
            builder.setNegativeButton(AppStrings.updateLaterBtn(lang)) { d, _ ->
                d.dismiss()
            }
        }
        runCatching { builder.show() }.onFailure { activePromptSig = null }
    }

    fun resumePendingInstallIfPermitted(activity: AppCompatActivity) {
        val apkPath = pendingInstallApkPath ?: return
        val file = File(apkPath)
        if (!file.exists()) {
            pendingInstallApkPath = null
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
            return
        }
        val ver = pendingInstallVersionName ?: ""
        pendingInstallApkPath = null
        pendingInstallVersionName = null
        launchAndroidInstaller(activity, file, ver)
    }

    fun downloadAndInstallWithCallbacks(
        activity: AppCompatActivity,
        update: AppUpdateConfig,
        onProgress: (percent: Int, statusLabel: String) -> Unit,
        onFinished: (ok: Boolean, errorMsg: String?) -> Unit
    ) {
        if (!BuildConfig.ALLOW_SELF_UPDATE) {
            onFinished(false, "In-app APK updates are disabled in this distribution")
            return
        }
        if (isDownloading) return
        if (activity.isFinishing || activity.isDestroyed) return

        val appCtx = activity.applicationContext
        val url = update.apkUrl.trim()
        if (!url.startsWith("https://")) {
            onFinished(false, "HTTPS is required for APK updates")
            return
        }

        isDownloading = true
        val ver = update.latestVersionName.ifBlank { "#${update.latestVersionCode}" }
        RemoteLogUploader.sendUserActionEvent(
            appCtx,
            "AppUpdateDownloadStarted",
            mapOf("latest_version_code" to update.latestVersionCode, "latest_version_name" to ver, "apk_url" to url)
        )

        executor.execute {
            val startMs = System.currentTimeMillis()
            try {
                val updatesDir = File(appCtx.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }
                val targetFile = File(updatesDir, APK_FILENAME)
                if (targetFile.exists()) targetFile.delete()

                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Tafer-Android/${BuildConfig.VERSION_NAME}")
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code} ${resp.message}")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty APK response")
                    val totalBytes = body.contentLength()
                    var downloadedBytes = 0L
                    var lastUiMs = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                downloadedBytes += read
                                val now = System.currentTimeMillis()
                                if (now - lastUiMs >= 100L) {
                                    lastUiMs = now
                                    val mbDone = downloadedBytes / (1024.0 * 1024.0)
                                    val pct = if (totalBytes > 0L) {
                                        ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                    } else -1
                                    val label = if (totalBytes > 0L) {
                                        val mbTot = totalBytes / (1024.0 * 1024.0)
                                        String.format("%.1f / %.1f MB (%d%%)", mbDone, mbTot, pct)
                                    } else {
                                        String.format("%.1f MB...", mbDone)
                                    }
                                    mainHandler.post { onProgress(pct, label) }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (targetFile.length() < 100_000L) {
                        throw IllegalStateException("Downloaded file too small (${targetFile.length()} bytes)")
                    }

                    val expectedSha = update.sha256.trim()
                    if (!expectedSha.matches(Regex("^[0-9a-fA-F]{64}$"))) {
                        targetFile.delete()
                        throw SecurityException("Missing or invalid APK SHA-256 checksum")
                    }
                    val actualHash = computeSha256(targetFile)
                    if (!actualHash.equals(expectedSha, ignoreCase = true)) {
                        targetFile.delete()
                        throw SecurityException("APK SHA-256 mismatch")
                    }
                }

                val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
                RemoteLogUploader.sendUserActionEvent(
                    appCtx,
                    "AppUpdateDownloaded",
                    mapOf(
                        "latest_version_code" to update.latestVersionCode,
                        "latest_version_name" to ver,
                        "size_bytes" to targetFile.length(),
                        "duration_ms" to elapsedMs
                    )
                )

                mainHandler.post {
                    isDownloading = false
                    onFinished(true, null)
                    installDownloadedApk(activity, targetFile, ver)
                }
            } catch (e: Exception) {
                RemoteLogUploader.sendErrorEvent(
                    appCtx,
                    "InAppUpdateManager.download",
                    e,
                    mapOf("apk_url" to url, "latest_version_code" to update.latestVersionCode)
                )
                mainHandler.post {
                    isDownloading = false
                    onFinished(false, e.message ?: "Network error")
                }
            }
        }
    }

    private fun installDownloadedApk(activity: AppCompatActivity, apkFile: File, versionName: String) {
        if (activity.isFinishing || activity.isDestroyed) return
        val lang = ConfigStore(activity.applicationContext).appLanguage

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
            pendingInstallApkPath = apkFile.absolutePath
            pendingInstallVersionName = versionName
            AlertDialog.Builder(activity)
                .setTitle("Allow app updates")
                .setMessage("Turn on 'Allow from this source' for Tafer. The update installer will open automatically when you return.")
                .setPositiveButton("Open settings") { _, _ ->
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    )
                    runCatching { activity.startActivity(settingsIntent) }
                }
                .setNegativeButton("Cancel") { _, _ ->
                    pendingInstallApkPath = null
                }
                .show()
            return
        }

        launchAndroidInstaller(activity, apkFile, versionName)
    }

    private fun launchAndroidInstaller(activity: AppCompatActivity, apkFile: File, versionName: String) {
        val appCtx = activity.applicationContext
        val apkUri = FileProvider.getUriForFile(
            appCtx,
            "${appCtx.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        runCatching {
            activity.startActivity(installIntent)
            RemoteLogUploader.sendUserActionEvent(
                appCtx,
                "AppUpdateInstallLaunched",
                mapOf("version_name" to versionName, "apk_bytes" to apkFile.length())
            )
        }.onFailure { err ->
            RemoteLogUploader.sendErrorEvent(appCtx, "InAppUpdateManager.launchInstaller", err)
            Toast.makeText(activity, "Could not launch installer: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    internal fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Tafer Updates",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Beta announcements and in-app APK update alerts"
            }
            mgr.createNotificationChannel(channel)
        }
    }
}
