package com.ridecopilot

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class CopilotNotificationListenerService : NotificationListenerService() {

    private lateinit var config: ConfigStore

    @Volatile
    private var lastMapsNotifSig: String = ""

    @Volatile
    private var lastMapsNotifMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        config = ConfigStore(applicationContext)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d(TAG, "NotificationListenerService connected")
        config.appendDebugCapture(
            "Service",
            packageName,
            listOf("NotificationListener connected")
        )
        val active = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val mapsCount = active.count { it.packageName == ParserConfig.GOOGLE_MAPS_PACKAGE }
        RemoteLogUploader.sendServiceHealthEvent(
            context = applicationContext,
            serviceName = "NotificationListener",
            eventType = "Connected",
            details = mapOf(
                "active_notif_count" to active.size,
                "active_maps_notif_count" to mapsCount
            )
        )
        RemoteConfigManager.getActiveConfig(applicationContext)
        active.filter { it.packageName == ParserConfig.GOOGLE_MAPS_PACKAGE }
            .forEach { sbn -> runCatching { handleGoogleMaps(sbn) } }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(TAG, "NotificationListenerService disconnected")
        RemoteLogUploader.sendServiceHealthEvent(
            context = applicationContext,
            serviceName = "NotificationListener",
            eventType = "Disconnected"
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (!config.copilotEnabled) return

        try {
            if (pkg == ParserConfig.GOOGLE_MAPS_PACKAGE) {
                handleGoogleMaps(sbn)
                return
            }

            if (config.isPausedNow()) return
            val activeParserConfig = RemoteConfigManager.getActiveConfig(applicationContext)
            if (pkg in activeParserConfig.driverPackages) {
                handleDriverNotification(sbn, pkg)
            }
        } catch (e: Exception) {
            RemoteLogUploader.sendErrorEvent(
                context = applicationContext,
                component = "CopilotNotificationListenerService",
                throwable = e,
                details = mapOf("package_name" to pkg)
            )
        }
    }

    private fun handleGoogleMaps(sbn: StatusBarNotification) {
        val notif = sbn.notification ?: return
        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val infoText = extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()

        // Skip rapid duplicate Maps notification updates (turn-by-turn ticker)
        val sig = "$title|$text|$subText|$bigText|${sbn.isOngoing}"
        val now = System.currentTimeMillis()
        if (sig == lastMapsNotifSig && (now - lastMapsNotifMs) < 15_000L) return
        lastMapsNotifSig = sig
        lastMapsNotifMs = now

        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?: emptyList()

        val raw = RawMapsNotification(
            title = title,
            text = text,
            subText = subText,
            bigText = bigText,
            infoText = infoText,
            isOngoing = sbn.isOngoing,
            summaryText = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString(),
            titleBig = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString(),
            textLines = textLines,
            tickerText = notif.tickerText?.toString(),
            channelId = notif.channelId,
            category = notif.category
        )

        if (MapsNotificationParser.isStartingNavigationNotification(raw)) {
            MapsDestinationTracker.onNavigationStarting(applicationContext, raw)
            return
        }

        val parsed = MapsNotificationParser.parse(raw)
        MapsDestinationTracker.onNavigationCaptured(
            context = applicationContext,
            channel = "notification",
            parsed = parsed,
            rawNotif = raw
        )
    }

    private fun handleDriverNotification(sbn: StatusBarNotification, pkg: String) {
        val extras = sbn.notification?.extras ?: return
        val lines = mutableListOf<String>()

        listOf(
            Notification.EXTRA_TITLE,
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_INFO_TEXT
        ).forEach { key ->
            extras.getCharSequence(key)?.toString()?.split("\n")?.forEach { part ->
                part.trim().takeIf { it.isNotEmpty() }?.let { lines.add(it) }
            }
        }

        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        textLines?.forEach { cs ->
            cs?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { lines.add(it) }
        }

        if (lines.isNotEmpty()) {
            OfferDispatcher.processLines(applicationContext, "Notif", pkg, lines)
        }
    }

    companion object {
        private const val TAG = "RideCopilotNotif"
    }
}
