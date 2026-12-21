package com.ridecopilot

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object RemoteConfigManager {

    private const val REFRESH_INTERVAL_MS = 30 * 60 * 1000L
    private val executor = Executors.newSingleThreadExecutor()

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedConfig: ParserConfig? = null

    @Volatile
    private var lastFetchAttemptMs: Long = 0L

    fun getActiveConfig(context: Context): ParserConfig {
        val current = cachedConfig
        if (current != null) {
            maybeRefreshInBackground(context)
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
        maybeRefreshInBackground(context)
        return loaded
    }

    fun forceRefresh(context: Context, onDone: (Boolean, String) -> Unit) {
        val store = ConfigStore(context.applicationContext)
        val url = store.remoteConfigUrl
        if (url.isBlank()) {
            onDone(false, "Remote config URL is not set")
            return
        }

        lastFetchAttemptMs = System.currentTimeMillis()
        executor.execute {
            try {
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        onDone(false, "HTTP error ${resp.code}")
                        return@execute
                    }
                    val body = resp.body?.string() ?: ""
                    val parsed = ParserConfig.fromJson(body)
                    if (parsed == null) {
                        onDone(false, "Invalid JSON in parser_config.json")
                        return@execute
                    }
                    store.cachedRemoteConfigJson = body
                    store.activeConfigVersion = parsed.configVersion
                    cachedConfig = parsed
                    AnnouncementNotifier.sync(context, parsed.announcement)
                    onDone(true, "Config v${parsed.configVersion} loaded (${parsed.driverPackages.size} apps)")
                }
            } catch (e: Exception) {
                onDone(false, e.message ?: "Network error")
            }
        }
    }

    private fun maybeRefreshInBackground(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastFetchAttemptMs < REFRESH_INTERVAL_MS) return
        val store = ConfigStore(context.applicationContext)
        if (store.remoteConfigUrl.isBlank()) return
        forceRefresh(context) { _, _ -> }
    }
}
