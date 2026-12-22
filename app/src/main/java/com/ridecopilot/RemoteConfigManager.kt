package com.ridecopilot

import android.content.Context
import android.os.Handler
import android.os.Looper
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object RemoteConfigManager {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<(ParserConfig) -> Unit>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedConfig: ParserConfig? = null

    @Volatile
    private var lastFetchAttemptMs: Long = 0L

    fun addListener(listener: (ParserConfig) -> Unit) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
        }
    }

    fun removeListener(listener: (ParserConfig) -> Unit) {
        listeners.remove(listener)
    }

    fun getActiveConfig(context: Context, foreground: Boolean = false): ParserConfig {
        val current = cachedConfig
        if (current != null) {
            maybeRefreshInBackground(context, current, foreground)
            return current
        }

        val store = ConfigStore(context.applicationContext)
        val savedJson = store.cachedRemoteConfigJson
        val loaded = if (savedJson.isNotBlank()) {
            ParserConfig.fromJson(savedJson) ?: ParserConfig.DEFAULT
        } else {
            ParserConfig.DEFAULT
        }
        cachedConfig = loaded
        maybeRefreshInBackground(context, loaded, foreground)
        return loaded
    }

    fun forceRefresh(context: Context, trigger: String = "manual", onDone: (Boolean, String) -> Unit) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val url = store.remoteConfigUrl
        if (url.isBlank()) {
            onDone(false, "Remote config URL is not set")
            return
        }

        val prevVersion = store.activeConfigVersion
        val startMs = System.currentTimeMillis()
        lastFetchAttemptMs = startMs
        executor.execute {
            try {
                val sep = if (url.contains("?")) "&" else "?"
                val bustUrl = "$url${sep}_t=$startMs"
                val reqBuilder = Request.Builder()
                    .url(bustUrl)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .header("Cache-Control", "no-cache, no-store, must-revalidate")
                    .header("Pragma", "no-cache")
                    .get()
                if (BuildConfig.DEFAULT_APP_API_KEY.isNotBlank()) {
                    reqBuilder.header("X-Tafer-Key", BuildConfig.DEFAULT_APP_API_KEY)
                }
                val req = reqBuilder.build()
                client.newCall(req).execute().use { resp ->
                    val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
                    if (!resp.isSuccessful) {
                        RemoteLogUploader.sendConfigSyncEvent(
                            context = appCtx,
                            ok = false,
                            trigger = trigger,
                            previousVersion = prevVersion,
                            newVersion = prevVersion,
                            httpCode = resp.code,
                            latencyMs = latencyMs,
                            errorMsg = "HTTP ${resp.code}"
                        )
                        onDone(false, "HTTP error ${resp.code}")
                        return@execute
                    }
                    val body = resp.body?.string() ?: ""
                    val parsed = ParserConfig.fromJson(body)
                    if (parsed == null) {
                        RemoteLogUploader.sendConfigSyncEvent(
                            context = appCtx,
                            ok = false,
                            trigger = trigger,
                            previousVersion = prevVersion,
                            newVersion = prevVersion,
                            httpCode = resp.code,
                            latencyMs = latencyMs,
                            errorMsg = "Invalid JSON"
                        )
                        onDone(false, "Invalid JSON in parser_config.json")
                        return@execute
                    }
                    val changed = body != store.cachedRemoteConfigJson || parsed.configVersion != prevVersion
                    store.cachedRemoteConfigJson = body
                    store.activeConfigVersion = parsed.configVersion
                    cachedConfig = parsed

                    AnnouncementNotifier.syncAll(appCtx, parsed)
                    AnnouncementNotifier.syncFeedbackReplies(appCtx, parsed)
                    InAppUpdateManager.notifyIfUpdateAvailable(appCtx, parsed.appUpdate)

                    if (changed || trigger == "manual") {
                        store.appendDebugCapture(
                            "RemoteConfig",
                            appCtx.packageName,
                            listOf("trigger=$trigger", "v=${parsed.configVersion}", "apps=${parsed.driverPackages.size}", "changed=$changed")
                        )
                        RemoteLogUploader.sendConfigSyncEvent(
                            context = appCtx,
                            ok = true,
                            trigger = trigger,
                            previousVersion = prevVersion,
                            newVersion = parsed.configVersion,
                            httpCode = resp.code,
                            latencyMs = latencyMs,
                            errorMsg = null
                        )
                    }

                    mainHandler.post {
                        listeners.forEach { listener ->
                            runCatching { listener(parsed) }
                        }
                    }
                    onDone(true, "Config v${parsed.configVersion} loaded (${parsed.driverPackages.size} apps)")
                }
            } catch (e: Exception) {
                val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
                RemoteLogUploader.sendConfigSyncEvent(
                    context = appCtx,
                    ok = false,
                    trigger = trigger,
                    previousVersion = prevVersion,
                    newVersion = prevVersion,
                    httpCode = null,
                    latencyMs = latencyMs,
                    errorMsg = e.message ?: "Network error"
                )
                onDone(false, e.message ?: "Network error")
            }
        }
    }

    private fun maybeRefreshInBackground(context: Context, current: ParserConfig, foreground: Boolean) {
        val now = System.currentTimeMillis()
        val intervalMs = if (foreground) {
            current.tuning.foregroundRefreshIntervalSec * 1000L
        } else {
            current.tuning.configRefreshIntervalSec * 1000L
        }
        if (now - lastFetchAttemptMs < intervalMs) return
        val store = ConfigStore(context.applicationContext)
        if (store.remoteConfigUrl.isBlank()) return
        forceRefresh(context, trigger = if (foreground) "foreground_auto" else "background_auto") { _, _ -> }
    }
}
