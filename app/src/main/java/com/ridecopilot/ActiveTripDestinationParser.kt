package com.ridecopilot

data class ActiveTripDestination(
    val platform: String,
    val destination: String
)

/**
 * Extracts the real drop-off / destination address from an accepted or ongoing trip screen
 * in Uber Driver, Rapido Captain, Ola Driver, Grab, inDrive, or Namma Yatri.
 *
 * This covers the common real-world case where the driver taps "Navigate" inside Uber/Rapido
 * and Google Maps launches directly into turn-by-turn mode (skipping the Directions preview screen).
 */
object ActiveTripDestinationParser {

    private val ACTIVE_TRIP_HINTS = listOf(
        "navigate", "naviguer",
        "dropping off", "drop off", "drop-off", "dropoff", "dépose", "dépôt",
        "start trip", "start ride", "complete trip", "complete ride", "end trip",
        "slide to complete", "terminer la course", "démarrer la course",
        "on trip", "en course", "heading to drop", "way to drop",
        "arrived at pickup", "call rider", "call customer", "message rider", "otp", "pin"
    )

    private val INLINE_DEST_REGEX = Regex(
        """(?i)^(?:drop[\s-]?off|dropping\s+off|destination|heading\s+to|dépose|depose|dépôt|depot|going\s+to|en\s+route\s+vers)\s*(?:at|to|:|-|·)?\s+(.+)$"""
    )

    private val DROP_LABEL_EXACT = setOf(
        "drop", "drop off", "drop-off", "dropoff", "dropping off",
        "drop location", "dropoff location", "drop-off location",
        "destination", "dépose", "depose", "dépôt", "depot", "drop point"
    )

    private val PICKUP_LABEL_PREFIXES = listOf(
        "pickup", "pick-up", "pick up", "picking up", "prise en charge", "départ", "depart"
    )

    private val FARE_OR_NUMERIC_REGEX = Regex(
        """(?i)(?:₹|rs\.?|inr|€|\$|£|rm|฿|₱|rp)\s*\d|^(?:in\s+|dans\s+)?\(?\d+(?:[.,]\d+)?\s*(?:kms?|km|m|mi|ft|yd|min|mins|hr|hrs|h)\)?(?:\s+away)?$|^\d[\d\s:.,/%-]*$"""
    )

    private val UI_NOISE_EXACT = setOf(
        "navigate", "naviguer", "start trip", "start ride", "complete trip", "complete ride",
        "end trip", "cancel", "cancel trip", "cancel ride", "annuler", "call", "appeler",
        "message", "chat", "help", "safety", "support", "emergency", "sos", "cash", "upi",
        "online", "offline", "accept", "decline", "refuser", "accepter", "waybill",
        "slide to start", "slide to complete", "slide to arrive", "arrived", "arrived at pickup",
        "rider", "passenger", "customer", "otp", "enter otp", "verify otp", "pin",
        "uber", "uber driver", "rapido", "rapido captain", "ola", "ola driver",
        "grab", "grab driver", "indrive", "namma yatri", "destination", "drop", "drop off",
        "drop-off", "dropoff", "dropping off", "pickup", "pick-up", "picking up",
        "on trip", "trip details", "ride details", "share", "more", "options", "menu"
    )

    fun parse(
        packageName: String,
        rawLines: List<String>,
        parserConfig: ParserConfig = ParserConfig.DEFAULT
    ): ActiveTripDestination? {
        val lines = rawLines.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (lines.size < 2) return null

        val lowerAll = lines.joinToString(" | ").lowercase()
        val looksLikeActiveTrip = ACTIVE_TRIP_HINTS.any { lowerAll.contains(it) }
        if (!looksLikeActiveTrip) return null

        val platform = parserConfig.resolvePlatformName(packageName)

        // 1. Explicit inline label: "Drop-off: Koramangala 4th Block" or "Dropping off at MG Road"
        for (line in lines) {
            INLINE_DEST_REGEX.find(line)?.let { match ->
                val candidate = match.groupValues[1].trim()
                if (isLikelyTripAddress(candidate)) {
                    return ActiveTripDestination(platform, candidate)
                }
            }
        }

        // 2. Standalone drop-off header followed by address on the next 1-2 lines
        for (i in lines.indices) {
            val lower = lines[i].lowercase().trimEnd(':', '-', ' ')
            if (lower in DROP_LABEL_EXACT) {
                for (j in (i + 1) until minOf(lines.size, i + 3)) {
                    val candidate = lines[j]
                    if (isLikelyTripAddress(candidate)) {
                        return ActiveTripDestination(platform, candidate)
                    }
                }
            }
        }

        return null
    }

    internal fun isLikelyTripAddress(raw: String): Boolean {
        val s = raw.trim()
        if (s.length < 4 || s.length > 140) return false
        val lower = s.lowercase()
        if (lower in UI_NOISE_EXACT) return false
        if (PICKUP_LABEL_PREFIXES.any { lower == it || lower.startsWith("$it:") || lower.startsWith("$it ") }) {
            return false
        }
        if (FARE_OR_NUMERIC_REGEX.containsMatchIn(s)) return false
        if (!MapsNotificationParser.isLikelyDestination(s)) return false
        return true
    }
}
