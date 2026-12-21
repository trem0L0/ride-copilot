package com.ridecopilot

data class RawMapsNotification(
    val title: String?,
    val text: String?,
    val subText: String?,
    val bigText: String?,
    val infoText: String?,
    val isOngoing: Boolean
)

data class ParsedMapsNavigation(
    val destination: String?,
    val eta: String?,
    val etaMinutes: Int? = null
)

object MapsNotificationParser {

    private val ETA_CLOCK_REGEX = Regex(
        """(?i)(?:arriv[eé]e\s*(?:[aà]|:)?\s*|eta\s*:?\s*)?(\d{1,2}\s*[:h]\s*\d{2}(?:\s*[AP]M)?)"""
    )
    private val DURATION_HR_MIN_REGEX = Regex(
        """(?i)\b(\d+)\s*(?:h|hr|hrs|heure|heures)\s*(?:(\d{1,2})\s*(?:min|mins|minute|minutes|m)?)?\b"""
    )
    private val DURATION_MIN_ONLY_REGEX = Regex(
        """(?i)\b(\d+)\s*(?:min|mins|minute|minutes)\b"""
    )
    private val DURATION_HINT_REGEX = Regex(
        """(?i)\b\d+\s*(?:h|hr|hrs|heure|heures|min|mins|minute|minutes)\b"""
    )
    private val DISTANCE_REGEX = Regex(
        """(?i)\b\d+(?:[.,]\d+)?\s*(?:kms?|m|mi|ft)\b"""
    )
    private val DEST_PREFIX_REGEX = Regex(
        """(?i)^(?:en route vers|heading to|towards|vers|to|direction|destination\s*:?)\s+(.+)$"""
    )
    private val MANEUVER_REGEX = Regex(
        """(?i)^(?:turn\s+(?:left|right|slight|sharp)|head\s+(?:north|south|east|west)|continue\b|take\s+(?:the\s+)?exit|keep\s+(?:left|right)|merge\b|make\s+a\s+u-?turn|tournez\b|continuez\b|prenez\b|restez\b|faites\s+demi-tour|in\s+\d+\s*(?:m|km|ft)\b|dans\s+\d+\s*(?:m|km)\b)"""
    )

    fun parse(raw: RawMapsNotification): ParsedMapsNavigation? {
        if (!raw.isOngoing) return null

        val fields = listOfNotNull(
            raw.subText?.trim()?.takeIf { it.isNotEmpty() },
            raw.text?.trim()?.takeIf { it.isNotEmpty() },
            raw.bigText?.trim()?.takeIf { it.isNotEmpty() },
            raw.infoText?.trim()?.takeIf { it.isNotEmpty() },
            raw.title?.trim()?.takeIf { it.isNotEmpty() }
        )
        if (fields.isEmpty()) return null

        val combined = fields.joinToString(" · ")
        val etaClock = ETA_CLOCK_REGEX.find(combined)?.groupValues?.get(1)
            ?.replace(Regex("""\s*h\s*""", RegexOption.IGNORE_CASE), ":")
            ?.trim()

        val etaMinutes = extractEtaMinutes(combined)
        val eta = etaClock ?: etaMinutes?.let { "${it} min" }

        if (etaClock == null && etaMinutes == null && !DURATION_HINT_REGEX.containsMatchIn(combined)) {
            return null
        }

        val destination = extractDestination(raw)
        return ParsedMapsNavigation(destination = destination, eta = eta, etaMinutes = etaMinutes)
    }

    private fun extractEtaMinutes(text: String): Int? {
        DURATION_HR_MIN_REGEX.find(text)?.let { match ->
            val hours = match.groupValues[1].toIntOrNull() ?: 0
            val mins = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
            val total = hours * 60 + mins
            // Exclude clock times like "10 h 45" if hours look like a clock hour (>12) with no "hr" label
            if (total in 1..720) return total
        }
        DURATION_MIN_ONLY_REGEX.find(text)?.let { match ->
            val mins = match.groupValues[1].toIntOrNull() ?: return null
            if (mins in 1..600) return mins
        }
        return null
    }

    private fun extractDestination(raw: RawMapsNotification): String? {
        val candidates = listOfNotNull(
            raw.subText?.trim(),
            raw.infoText?.trim(),
            raw.text?.trim(),
            raw.bigText?.trim(),
            raw.title?.trim()
        ).filter { it.isNotEmpty() }

        for (candidate in candidates) {
            val parts = candidate.split("·", "•", "|", "\n", " - ").map { it.trim() }
            for (part in parts) {
                DEST_PREFIX_REGEX.find(part)?.let {
                    val dest = it.groupValues[1].trim()
                    if (dest.isNotEmpty() && !MANEUVER_REGEX.containsMatchIn(dest)) {
                        return dest
                    }
                }
            }
        }

        val fallbackFields = listOfNotNull(raw.subText?.trim(), raw.infoText?.trim())
        for (field in fallbackFields) {
            val parts = field.split("·", "•", "|", "\n", " - ").map { it.trim() }
            for (part in parts) {
                if (part.isNotEmpty() &&
                    !DURATION_HINT_REGEX.containsMatchIn(part) &&
                    !DISTANCE_REGEX.containsMatchIn(part) &&
                    !ETA_CLOCK_REGEX.containsMatchIn(part) &&
                    !MANEUVER_REGEX.containsMatchIn(part) &&
                    !part.lowercase().contains("eta") &&
                    !part.lowercase().contains("arrivée") &&
                    !part.lowercase().contains("arrivee")
                ) {
                    return part
                }
            }
        }
        return null
    }
}
