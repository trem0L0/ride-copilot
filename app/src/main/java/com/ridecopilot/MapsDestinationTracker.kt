package com.ridecopilot

import android.content.Context
import android.util.Log
import java.util.concurrent.Executors

object MapsDestinationTracker {

    private const val TAG = "RideCopilotMaps"
    private const val FRESH_DEST_WINDOW_MS = 30_000L
    private const val RECENT_OFFER_WINDOW_MS = 90_000L
    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    private var lastGeocodedDest: String? = null

    @Volatile
    private var lastDestinationSetMs: Long = 0L

    @Volatile
    private var recentOfferDropLocation: String? = null

    @Volatile
    private var recentOfferPlatform: String? = null

    @Volatile
    private var recentOfferDropMs: Long = 0L

    @Volatile
    private var lastDebugSig: String = ""

    @Volatile
    private var lastDebugMs: Long = 0L

    fun rememberRecentOfferDrop(platform: String, dropLocation: String) {
        val clean = dropLocation.trim()
        if (clean.isBlank() || !MapsNotificationParser.isLikelyDestination(clean)) return
        recentOfferPlatform = platform
        recentOfferDropLocation = clean
        recentOfferDropMs = System.currentTimeMillis()
    }

    fun onRideAcceptedDestination(
        context: Context,
        platform: String,
        destination: String,
        channel: String = "accepted_ride"
    ) {
        val clean = destination.trim()
        if (clean.isBlank() || !MapsNotificationParser.isLikelyDestination(clean)) return
        val appCtx = context.applicationContext
        val config = ConfigStore(appCtx)
        val now = System.currentTimeMillis()
        lastDestinationSetMs = now
        config.lastMapsUpdatedMs = now
        config.lastMapsCaptureChannel = channel

        val needGeocode = !clean.equals(lastGeocodedDest, ignoreCase = true) ||
            !clean.equals(config.targetDestination, ignoreCase = true) ||
            config.targetLat == null || config.targetLng == null

        if (needGeocode) {
            config.appendDebugCapture(
                "Maps/$channel",
                ParserConfig.GOOGLE_MAPS_PACKAGE,
                listOf("platform=$platform", "dest=$clean")
            )
            geocodeAndSaveDestination(
                appCtx = appCtx,
                config = config,
                dest = clean,
                channel = channel,
                rawNotif = null,
                rawUiLines = emptyList(),
                parsed = ParsedMapsNavigation(destination = clean, eta = null, etaMinutes = null)
            )
        }
    }

    fun onNavigationStarting(context: Context, rawNotif: RawMapsNotification? = null) {
        val appCtx = context.applicationContext
        val config = ConfigStore(appCtx)
        val now = System.currentTimeMillis()

        // 1. Keep fresh destination captured from Maps Directions or accepted/active ride
        if (config.targetDestination.isNotBlank() && (now - lastDestinationSetMs) <= FRESH_DEST_WINDOW_MS) {
            config.appendDebugCapture(
                "Maps/nav_start",
                ParserConfig.GOOGLE_MAPS_PACKAGE,
                listOf("action=keep_fresh", "dest=${config.targetDestination}")
            )
            return
        }

        // 2. Fallback: promote dropLocation from a ride offer seen in the last 90 seconds
        val recentDrop = recentOfferDropLocation
        if (!recentDrop.isNullOrBlank() && (now - recentOfferDropMs) <= RECENT_OFFER_WINDOW_MS) {
            config.appendDebugCapture(
                "Maps/nav_start",
                ParserConfig.GOOGLE_MAPS_PACKAGE,
                listOf("action=promote_recent_offer", "platform=${recentOfferPlatform ?: "Ride"}", "dest=$recentDrop")
            )
            onRideAcceptedDestination(
                context = appCtx,
                platform = recentOfferPlatform ?: "Ride",
                destination = recentDrop,
                channel = "recent_offer_fallback"
            )
            return
        }

        // 3. Safety net: clear stale destination from an older trip so detour math never uses an outdated address
        if (config.targetDestination.isNotBlank()) {
            val oldDest = config.targetDestination
            config.targetDestination = ""
            config.targetLat = null
            config.targetLng = null
            config.lastMapsGeocodeStatus = ""
            lastGeocodedDest = null
            config.appendDebugCapture(
                "Maps/nav_start",
                ParserConfig.GOOGLE_MAPS_PACKAGE,
                listOf("action=cleared_stale", "old_dest=$oldDest", "title=${rawNotif?.title ?: "-"}")
            )
        }
    }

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
            return
        }

        val parsedEtaMins = when {
            parsed.etaMinutes != null && parsed.etaMinutes > 0 -> parsed.etaMinutes
            parsed.eta != null -> {
                val minMatch = Regex("""(\d+)\s*(?:min|m)\b""", RegexOption.IGNORE_CASE).find(parsed.eta)
                val hrMatch = Regex("""(\d+)\s*(?:h|hr|hour)""", RegexOption.IGNORE_CASE).find(parsed.eta)
                ((hrMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0) * 60 +
                    (minMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0)).takeIf { it > 0 }
            }
            else -> null
        }

        // Avoid rewriting SharedPreferences on every Maps frame when ETA and channel are unchanged
        val etaChanged = (parsed.eta != null && parsed.eta != config.currentEta) ||
            (parsedEtaMins != null && parsedEtaMins != config.currentEtaMinutes)
        if (etaChanged || config.lastMapsCaptureChannel != channel || (now - config.lastMapsUpdatedMs) >= 15_000L) {
            config.lastMapsUpdatedMs = now
            if (config.lastMapsCaptureChannel != channel) config.lastMapsCaptureChannel = channel
            if (parsed.eta != null && parsed.eta != config.currentEta) config.currentEta = parsed.eta
            if (parsedEtaMins != null && parsedEtaMins != config.currentEtaMinutes) config.currentEtaMinutes = parsedEtaMins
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

        lastDestinationSetMs = now
        val needGeocode = !dest.equals(lastGeocodedDest, ignoreCase = true) ||
            !dest.equals(config.targetDestination, ignoreCase = true) ||
            config.targetLat == null || config.targetLng == null

        if (needGeocode) {
            geocodeAndSaveDestination(
                appCtx = appCtx,
                config = config,
                dest = dest,
                channel = channel,
                rawNotif = rawNotif,
                rawUiLines = rawUiLines,
                parsed = parsed
            )
        }
    }

    private fun geocodeAndSaveDestination(
        appCtx: Context,
        config: ConfigStore,
        dest: String,
        channel: String,
        rawNotif: RawMapsNotification?,
        rawUiLines: List<String>,
        parsed: ParsedMapsNavigation
    ) {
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

    fun markManualDestination(destination: String) {
        val clean = destination.trim()
        if (clean.isNotBlank()) {
            lastDestinationSetMs = System.currentTimeMillis()
            lastGeocodedDest = clean
        } else {
            lastDestinationSetMs = 0L
            lastGeocodedDest = null
        }
    }

    fun resetCache() {
        lastGeocodedDest = null
        lastDestinationSetMs = 0L
        recentOfferDropLocation = null
        recentOfferPlatform = null
        recentOfferDropMs = 0L
    }
}
