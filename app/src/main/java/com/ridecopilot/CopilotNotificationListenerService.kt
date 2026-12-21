package com.ridecopilot

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.Executors

class CopilotNotificationListenerService : NotificationListenerService() {

    private lateinit var config: ConfigStore
    private val executor = Executors.newSingleThreadExecutor()
    private var lastGeocodedDest: String? = null

    override fun onCreate() {
        super.onCreate()
        config = ConfigStore(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return

        if (pkg == ParserConfig.GOOGLE_MAPS_PACKAGE) {
            handleGoogleMaps(sbn)
            return
        }

        val activeParserConfig = RemoteConfigManager.getActiveConfig(applicationContext)
        if (pkg in activeParserConfig.driverPackages) {
            handleDriverNotification(sbn, pkg)
        }
    }

    private fun handleGoogleMaps(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras
        val raw = RawMapsNotification(
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            infoText = extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString(),
            isOngoing = sbn.isOngoing
        )

        val parsed = MapsNotificationParser.parse(raw)
        if (parsed == null) {
            if (raw.isOngoing && (!raw.title.isNullOrBlank() || !raw.text.isNullOrBlank())) {
                RemoteLogUploader.sendMapsNavEvent(applicationContext, raw, null, false, null)
            }
            return
        }
        config.lastMapsUpdatedMs = System.currentTimeMillis()
        parsed.eta?.let { etaStr ->
            config.currentEta = etaStr
        }
        if (parsed.etaMinutes != null && parsed.etaMinutes > 0) {
            config.currentEtaMinutes = parsed.etaMinutes
        } else {
            parsed.eta?.let { etaStr ->
                val minMatch = Regex("""(\d+)\s*(?:min|m)\b""", RegexOption.IGNORE_CASE).find(etaStr)
                val hrMatch = Regex("""(\d+)\s*(?:h|hr|hour)""", RegexOption.IGNORE_CASE).find(etaStr)
                val mins = (hrMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0) * 60 +
                    (minMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0)
                if (mins > 0) config.currentEtaMinutes = mins
            }
        }

        val dest = parsed.destination
        if (dest.isNullOrBlank()) {
            RemoteLogUploader.sendMapsNavEvent(applicationContext, raw, parsed, false, null)
            return
        }
        if (dest != lastGeocodedDest) {
            lastGeocodedDest = dest
            config.targetDestination = dest
            config.targetLat = null
            config.targetLng = null
            executor.execute {
                val point = GeoHelper.geocodeAddress(applicationContext, dest)
                if (point != null && config.targetDestination == dest) {
                    config.targetLat = point.lat
                    config.targetLng = point.lng
                }
                RemoteLogUploader.sendMapsNavEvent(applicationContext, raw, parsed, point != null, point)
            }
        }
    }

    private fun handleDriverNotification(sbn: StatusBarNotification, pkg: String) {
        val extras = sbn.notification.extras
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
}
