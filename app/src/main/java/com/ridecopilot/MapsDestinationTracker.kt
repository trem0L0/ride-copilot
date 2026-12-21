package com.ridecopilot

import android.content.Context
import android.util.Log
import java.util.concurrent.Executors

object MapsDestinationTracker {

    private const val TAG = "RideCopilotMaps"
    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    private var lastGeocodedDest: String? = null

    @Volatile
    private var lastDebugSig: String = ""

    @Volatile
    private var lastDebugMs: Long = 0L

    fun onNavigationCaptured(
        context: Context,
        channel: String,
        parsed: ParsedMapsNavigation?,
        rawNotif: RawMapsNotification? = null,
        rawUiLines: List<String> = emptyList()
    ) {
        val appCtx = context.applicationContext
        val config = ConfigStore(appCtx)

        val summaryLines = buildList {
            add("ch=$channel parsed=${parsed != null}")
            if (parsed != null) {
                add("dest=${parsed.destination ?: "NONE"} eta=${parsed.eta ?: "NONE"} (${parsed.etaMinutes ?: -1}m)")
            }
            if (rawNotif != null) {
                add("ongoing=${rawNotif.isOngoing} cat=${rawNotif.category ?: "-"} chId=${rawNotif.channelId ?: "-"}")
                rawNotif.title?.takeIf { it.isNotBlank() }?.let { add("title=$it") }
                rawNotif.text?.takeIf { it.isNotBlank() }?.let { add("text=$it") }
                rawNotif.subText?.takeIf { it.isNotBlank() }?.let { add("sub=$it") }
                rawNotif.bigText?.takeIf { it.isNotBlank() }?.let { add("big=$it") }
                rawNotif.infoText?.takeIf { it.isNotBlank() }?.let { add("info=$it") }
                if (rawNotif.textLines.isNotEmpty()) add("lines=${rawNotif.textLines.joinToString(" / ")}")
            }
            if (rawUiLines.isNotEmpty()) {
                add("ui=${rawUiLines.take(8).joinToString(" | ")}")
            }
        }

        val debugSig = "$channel|${parsed?.destination}|${parsed?.eta}|${rawNotif?.title}|${rawNotif?.subText}"
        val now = System.currentTimeMillis()
        if (debugSig != lastDebugSig || (now - lastDebugMs) >= 15_000L) {
            lastDebugSig = debugSig
            lastDebugMs = now
            Log.d(TAG, summaryLines.joinToString(" · "))
            config.appendDebugCapture("Maps/$channel", ParserConfig.GOOGLE_MAPS_PACKAGE, summaryLines)
        }

        if (parsed == null) {
            RemoteLogUploader.sendMapsNavEvent(
                context = appCtx,
                captureChannel = channel,
                raw = rawNotif,
                rawUiLines = rawUiLines,
                parsed = null,
                geocodeOk = false,
                point = null
            )
            return
        }

        config.lastMapsUpdatedMs = now
        config.lastMapsCaptureChannel = channel
        parsed.eta?.let { config.currentEta = it }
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

        val dest = parsed.destination?.trim()
        if (dest.isNullOrBlank()) {
            RemoteLogUploader.sendMapsNavEvent(
                context = appCtx,
                captureChannel = channel,
                raw = rawNotif,
                rawUiLines = rawUiLines,
                parsed = parsed,
                geocodeOk = config.targetLat != null && config.targetLng != null,
                point = if (config.targetLat != null && config.targetLng != null) {
                    LatLngPoint(config.targetLat!!, config.targetLng!!)
                } else null
            )
            return
        }

        val needGeocode = !dest.equals(lastGeocodedDest, ignoreCase = true) ||
            !dest.equals(config.targetDestination, ignoreCase = true) ||
            config.targetLat == null || config.targetLng == null

        if (needGeocode) {
            lastGeocodedDest = dest
            config.targetDestination = dest
            config.targetLat = null
            config.targetLng = null
            config.lastMapsGeocodeStatus = "pending"
            executor.execute {
                val point = GeoHelper.geocodeAddress(appCtx, dest)
                if (config.targetDestination == dest) {
                    if (point != null) {
                        config.targetLat = point.lat
                        config.targetLng = point.lng
                        config.lastMapsGeocodeStatus = "ok"
                    } else {
                        config.lastMapsGeocodeStatus = "failed"
                    }
                }
                Log.d(TAG, "Geocode [$dest] via $channel -> ${if (point != null) "${point.lat},${point.lng}" else "FAILED"}")
                config.appendDebugCapture(
                    "Maps/Geocode",
                    ParserConfig.GOOGLE_MAPS_PACKAGE,
                    listOf("dest=$dest", "channel=$channel", "ok=${point != null}", "latLng=${point?.lat},${point?.lng}")
                )
                RemoteLogUploader.sendMapsNavEvent(
                    context = appCtx,
                    captureChannel = channel,
                    raw = rawNotif,
                    rawUiLines = rawUiLines,
                    parsed = parsed,
                    geocodeOk = point != null,
                    point = point
                )
            }
        }
    }

    fun resetCache() {
        lastGeocodedDest = null
    }
}
