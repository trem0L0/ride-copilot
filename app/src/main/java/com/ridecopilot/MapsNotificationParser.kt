package com.ridecopilot

data class RawMapsNotification(
    val title: String?,
    val text: String?,
    val subText: String?,
    val bigText: String?,
    val infoText: String?,
    val isOngoing: Boolean,
    val summaryText: String? = null,
    val titleBig: String? = null,
    val textLines: List<String> = emptyList(),
    val tickerText: String? = null,
    val channelId: String? = null,
    val category: String? = null
)

data class ParsedMapsNavigation(
    val destination: String?,
    val eta: String?,
    val etaMinutes: Int? = null
)

data class MapsUiNode(
    val viewId: String?,
    val text: String?,
    val contentDescription: String?
)

object MapsNotificationParser {

    private val ETA_CLOCK_REGEX = Regex(
        """(?i)(?:arriv[eé]e\s*(?:[aà]|:)?\s*|eta\s*:?\s*)?(\d{1,2}\s*[:h]\s*\d{2}(?:\s*[AP]M)?)"""
    )
    private val STRICT_ETA_CLOCK_REGEX = Regex(
        """(?i)(?:(?:arriv[eé]e|arrival|eta)\s*(?:[aà]|:)?\s*(\d{1,2}\s*[:h]\s*\d{2}(?:\s*[AP]M)?)|(\d{1,2}\s*[:h]\s*\d{2}(?:\s*[AP]M)?)\s*(?:[A-Z]{2,4}\s+)?(?:eta|arriv[eé]e|arrival)\b)"""
    )
    private val STARTING_NAV_REGEX = Regex(
        """(?i)^(?:starting\s+navigation|d[eé]marrage\s+de\s+la\s+navigation|नेविगेशन\s+शुरू)"""
    )
    private val DURATION_HR_MIN_REGEX = Regex(
        """(?i)\b(\d+)\s*(?:h|hr|hrs|hour|hours|heure|heures)\s*(?:(\d{1,2})\s*(?:min|mins|minute|minutes|m)?)?\b"""
    )
    private val DURATION_MIN_ONLY_REGEX = Regex(
        """(?i)\b(\d+)\s*(?:min|mins|minute|minutes)\b"""
    )
    private val DURATION_HINT_REGEX = Regex(
        """(?i)\b\d+\s*(?:h|hr|hrs|hour|hours|heure|heures|min|mins|minute|minutes)\b"""
    )
    private val DISTANCE_REGEX = Regex(
        """(?i)^(?:in\s+|dans\s+)?\(?\d+(?:[.,]\d+)?\s*(?:kms?|m|mi|ft|yd)\)?(?:\s+away)?$"""
    )
    private val DEST_PREFIX_REGEX = Regex(
        """(?i)^(?:en route vers|itin[eé]raire vers|heading to|navigating to|driving to|vers|to|direction|destination\s*:?)\s+(.+)$"""
    )
    private val MANEUVER_REGEX = Regex(
        """(?i)^(?:turn\s+(?:left|right|slight|sharp)|slight\s+(?:left|right)|sharp\s+(?:left|right)|head\s+(?:north|south|east|west|northeast|northwest|southeast|southwest)|continue\b|take\s+(?:the\s+)?exit|keep\s+(?:left|right)|merge\b|make\s+a\s+u-?turn|at\s+the\s+roundabout|enter\s+the\s+roundabout|tournez\b|continuez\b|prenez\b|restez\b|faites\s+demi-tour|au\s+rond-point|rejoignez\b|serrez\b|in\s+\d+\s*(?:m|km|ft|mi)\b|dans\s+\d+\s*(?:m|km)\b|rerouting|recalcul|searching\s+for\s+gps|recherche\s+gps|exit\s+navigation|quitter\s+la\s+navigation)"""
    )
    private val NON_DEST_EXACT = setOf(
        "navigation", "google maps", "maps", "exit navigation", "quitter la navigation",
        "re-center", "recentrer", "start", "démarrer", "demarrer", "preview", "aperçu",
        "directions", "itinéraire", "itineraire", "your location", "votre position",
        "ma position", "choose destination", "choisir une destination", "search here",
        "rechercher ici", "search along route", "mute", "unmute", "steps", "étapes",
        "fastest route", "itinéraire le plus rapide", "usual traffic", "trafic habituel",
        "driving", "two-wheeler", "driving mode", "en voiture", "moto", "à pied", "walking",
        "overflow menu", "swap start and destination", "navigate up", "finding best route...",
        "finding best route", "voice search", "more options", "choose on map", "add stop",
        "plus d'options", "inverser le point de départ et la destination",
        "calcul du meilleur itinéraire...", "calcul du meilleur itinéraire",
        "recherche vocale", "choisir sur la carte", "ajouter un arrêt",
        "itinéraire le plus rapide, trafic habituel", "revenir en haut", "retour"
    )

    fun parse(raw: RawMapsNotification): ParsedMapsNavigation? {
        val isNavSignal = raw.isOngoing ||
            raw.category.equals("navigation", ignoreCase = true) ||
            (raw.channelId?.contains("foreground", ignoreCase = true) == true) ||
            (raw.channelId?.contains("nav", ignoreCase = true) == true)
        if (!isNavSignal) return null

        val fields = buildList {
            raw.subText?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.text?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.bigText?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.infoText?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.summaryText?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.titleBig?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.title?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.textLines.map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(it) }
            raw.tickerText?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        }.distinct()
        if (fields.isEmpty()) return null

        val combined = fields.joinToString(" · ")
        val etaClock = ETA_CLOCK_REGEX.find(combined)?.groupValues?.get(1)
            ?.replace(Regex("""\s*h\s*""", RegexOption.IGNORE_CASE), ":")
            ?.trim()

        val etaMinutes = extractEtaMinutes(combined)
        val eta = etaClock ?: etaMinutes?.let { "${it} min" }

        val destination = extractDestination(raw)
        if (etaClock == null && etaMinutes == null && !DURATION_HINT_REGEX.containsMatchIn(combined) && destination == null) {
            return null
        }

        return ParsedMapsNavigation(destination = destination, eta = eta, etaMinutes = etaMinutes)
    }

    internal fun extractEtaMinutes(text: String): Int? {
        DURATION_HR_MIN_REGEX.find(text)?.let { match ->
            val hours = match.groupValues[1].toIntOrNull() ?: 0
            val mins = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
            val total = hours * 60 + mins
            if (total in 1..720) return total
        }
        DURATION_MIN_ONLY_REGEX.find(text)?.let { match ->
            val mins = match.groupValues[1].toIntOrNull() ?: return null
            if (mins in 1..600) return mins
        }
        return null
    }

    internal fun extractEtaClock(text: String): String? =
        ETA_CLOCK_REGEX.find(text)?.groupValues?.get(1)
            ?.replace(Regex("""\s*h\s*""", RegexOption.IGNORE_CASE), ":")
            ?.trim()

    internal fun extractStrictEtaClock(text: String): String? {
        val m = STRICT_ETA_CLOCK_REGEX.find(text) ?: return null
        val raw = m.groupValues[1].ifBlank { m.groupValues[2] }
        return raw.replace(Regex("""\s*h\s*""", RegexOption.IGNORE_CASE), ":").trim().takeIf { it.isNotEmpty() }
    }

    fun isStartingNavigationNotification(raw: RawMapsNotification): Boolean {
        val t = raw.title?.trim().orEmpty()
        val x = raw.text?.trim().orEmpty()
        return STARTING_NAV_REGEX.containsMatchIn(t) || STARTING_NAV_REGEX.containsMatchIn(x)
    }

    internal fun isLikelyDestination(rawPart: String): Boolean {
        val part = rawPart.trim()
        if (part.length < 3 || part.length > 140) return false
        val lower = part.lowercase()
        if (lower in NON_DEST_EXACT) return false
        if (DURATION_HINT_REGEX.containsMatchIn(part)) return false
        if (DISTANCE_REGEX.containsMatchIn(part)) return false
        if (ETA_CLOCK_REGEX.containsMatchIn(part)) return false
        if (MANEUVER_REGEX.containsMatchIn(part)) return false
        if (lower.contains("eta") || lower.contains("arrivée") || lower.contains("arrivee")) return false
        if (lower.startsWith("best route") || lower.startsWith("fastest route") || lower.startsWith("similar eta")) return false
        if (part.all { !it.isLetter() }) return false
        return true
    }

    private fun extractDestination(raw: RawMapsNotification): String? {
        val candidates = buildList {
            raw.subText?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.infoText?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.summaryText?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.textLines.map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(it) }
            raw.text?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.bigText?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.titleBig?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.title?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            raw.tickerText?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        }

        for (candidate in candidates) {
            val parts = candidate.split("·", "•", "|", "\n", " - ").map { it.trim() }
            for (part in parts) {
                DEST_PREFIX_REGEX.find(part)?.let {
                    val dest = it.groupValues[1].trim()
                    if (isLikelyDestination(dest)) {
                        return dest
                    }
                }
            }
        }

        // Do NOT guess unprefixed street names (e.g. "Amphitheatre Pkwy") from turn-by-turn
        // notifications — Google Maps puts the current street / next road in title/subText/textLines.
        // Real final destinations come either from an explicit prefix above or from MapsUiParser.
        return null
    }
}

object MapsUiParser {

    private val DEST_DESC_PREFIX = Regex(
        """(?i)^(?:destination|choose destination|to|vers|en route vers|heading to|navigating to)\s*[:,\-]?\s*(.+)$"""
    )
    private val DEST_VIEW_ID_HINTS = listOf(
        "directions_endpoint_textbox",
        "destination_textbox",
        "directions_dest",
        "nav_destination",
        "navigation_destination",
        "trip_destination"
    )
    private val START_ORIGIN_PREFIXES = listOf(
        "start location", "starting point", "choose starting point",
        "point de départ", "point de depart", "choisir un point de départ",
        "origin", "from "
    )
    private val START_ORIGIN_LABELS = setOf(
        "your location", "votre position", "ma position", "choose starting point",
        "choisir un point de départ", "point de départ", "start location",
        "आपकी जगह", "आपका स्थान", "मेरी लोकेशन", "तुमचे स्थान", "ನಿಮ್ಮ ಸ್ಥಳ",
        "உங்கள் இருப்பிடம்", "మీ స్థానం", "আপনার অবস্থান", "તમારું સ્થાન"
    )
    private val NAV_SCREEN_HINTS = listOf(
        "exit navigation", "quitter la navigation", "re-center", "recentrer",
        "start", "démarrer", "demarrer", "steps", "étapes", "etapes",
        "preview", "aperçu", "apercu", "directions", "itinéraire", "itineraire",
        "add stop", "ajouter un arrêt", "share trip progress", "partager la progression",
        "शुरू करें", "दिशा-निर्देश", "नेविगेशन", "प्रारंभ करें", "தொடங்கு", "ప్రారంభించు"
    )

    fun parse(nodes: List<MapsUiNode>): ParsedMapsNavigation? {
        if (nodes.isEmpty()) return null

        val allTexts = nodes.flatMap { n ->
            listOfNotNull(n.text?.trim(), n.contentDescription?.trim())
        }.filter { it.isNotEmpty() }.distinct()
        if (allTexts.isEmpty()) return null

        val combined = allTexts.joinToString(" · ")
        val lowerCombined = combined.lowercase()
        val looksLikeRouteOrNav = NAV_SCREEN_HINTS.any { lowerCombined.contains(it) } ||
            MapsNotificationParser.extractEtaMinutes(combined) != null

        if (!looksLikeRouteOrNav) return null

        val etaMinutes = MapsNotificationParser.extractEtaMinutes(combined)
        // Require explicit ETA/Arrival label in UI screens so random business hours (e.g. "8:00 AM") aren't mistaken for ETA
        val etaClock = MapsNotificationParser.extractStrictEtaClock(combined)
            ?: if (etaMinutes != null) MapsNotificationParser.extractEtaClock(combined) else null
        val eta = etaClock ?: etaMinutes?.let { "$it min" }

        // 1. Explicit contentDescription like "Destination Koramangala" or "Destination: Gare de Lyon"
        for (node in nodes) {
            val desc = node.contentDescription?.trim() ?: continue
            DEST_DESC_PREFIX.find(desc)?.let { m ->
                val candidate = m.groupValues[1].trim()
                if (MapsNotificationParser.isLikelyDestination(candidate)) {
                    return ParsedMapsNavigation(destination = candidate, eta = eta, etaMinutes = etaMinutes)
                }
            }
        }

        // 2. Known Google Maps endpoint view IDs (skip origin textbox like "Your location" or "Start location ...")
        val endpointCandidates = mutableListOf<String>()
        for (node in nodes) {
            val id = node.viewId?.lowercase() ?: continue
            val isEndpoint = DEST_VIEW_ID_HINTS.any { id.contains(it) }
            if (!isEndpoint) continue
            val descLower = node.contentDescription?.trim()?.lowercase() ?: ""
            if (START_ORIGIN_PREFIXES.any { descLower.startsWith(it) }) continue
            val value = node.text?.trim()?.takeIf { it.isNotEmpty() }
                ?: node.contentDescription?.trim()?.takeIf { it.isNotEmpty() }
                ?: continue
            val cleaned = DEST_DESC_PREFIX.find(value)?.groupValues?.get(1)?.trim() ?: value
            if (cleaned.lowercase() !in START_ORIGIN_LABELS && MapsNotificationParser.isLikelyDestination(cleaned)) {
                endpointCandidates.add(cleaned)
            }
        }
        // In Directions screen, Google Maps uses two `directions_endpoint_textbox` views: [origin, destination]
        if (endpointCandidates.isNotEmpty()) {
            return ParsedMapsNavigation(
                destination = endpointCandidates.last(),
                eta = eta,
                etaMinutes = etaMinutes
            )
        }

        // 3. Fallback: if "Your location" / "Votre position" is present on a Directions screen,
        // the next clean non-UI text node right after it is usually the destination!
        val originIdx = allTexts.indexOfFirst { it.lowercase() in START_ORIGIN_LABELS }
        if (originIdx >= 0) {
            for (i in (originIdx + 1) until minOf(allTexts.size, originIdx + 5)) {
                val cand = allTexts[i]
                if (MapsNotificationParser.isLikelyDestination(cand)) {
                    return ParsedMapsNavigation(destination = cand, eta = eta, etaMinutes = etaMinutes)
                }
            }
        }

        // 4. Even if destination wasn't visible on this frame (e.g., active turn-by-turn nav),
        // still return ETA if available so ETA stays fresh.
        if (eta != null) {
            return ParsedMapsNavigation(destination = null, eta = eta, etaMinutes = etaMinutes)
        }
        return null
    }
}
