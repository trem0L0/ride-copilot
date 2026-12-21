package com.ridecopilot

data class ParsedRideOffer(
    val platform: String,
    val fareAmount: Double,
    val currencySymbol: String?,
    val pickupKm: Double,
    val tripKm: Double,
    val pickupLocation: String?,
    val dropLocation: String?,
    val durationMin: Int? = null
)

data class OfferParseDiagnosis(
    val offer: ParsedRideOffer?,
    val failReason: String?,
    val matchedTriggers: List<String>,
    val extractedFare: Double?,
    val extractedDistancesKm: List<Double>
)

object RideOfferParser {

    fun parse(
        packageName: String,
        visibleLines: List<String>,
        parserConfig: ParserConfig = ParserConfig.DEFAULT
    ): ParsedRideOffer? = parseWithDiagnosis(packageName, visibleLines, parserConfig).offer

    fun parseWithDiagnosis(
        packageName: String,
        visibleLines: List<String>,
        parserConfig: ParserConfig = ParserConfig.DEFAULT
    ): OfferParseDiagnosis {
        val cleaned = visibleLines.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) {
            return OfferParseDiagnosis(null, "empty_lines", emptyList(), null, emptyList())
        }

        val joinedLower = cleaned.joinToString(" ").lowercase()
        val matchedTriggers = parserConfig.offerTriggerWords.filter { joinedLower.contains(it) }
        if (matchedTriggers.isEmpty()) {
            return OfferParseDiagnosis(null, "no_trigger_word", emptyList(), null, emptyList())
        }

        val farePair = extractFare(cleaned, parserConfig)
        val distancesKm = extractDistancesKm(cleaned, parserConfig)
        if (farePair == null) {
            return OfferParseDiagnosis(
                offer = null,
                failReason = "no_fare_matched",
                matchedTriggers = matchedTriggers.take(6),
                extractedFare = null,
                extractedDistancesKm = distancesKm
            )
        }

        val (fare, symbol) = farePair
        val pickupKm: Double
        val tripKm: Double
        when {
            distancesKm.size >= 2 -> {
                pickupKm = distancesKm[0]
                tripKm = distancesKm[1]
            }
            distancesKm.size == 1 -> {
                pickupKm = 0.0
                tripKm = distancesKm[0]
            }
            else -> {
                return OfferParseDiagnosis(
                    offer = null,
                    failReason = "no_distance_matched",
                    matchedTriggers = matchedTriggers.take(6),
                    extractedFare = fare,
                    extractedDistancesKm = emptyList()
                )
            }
        }

        val (pickupLoc, dropLoc) = extractLocations(cleaned, parserConfig)
        val durationMin = extractDurationMinutes(cleaned)

        val parsed = ParsedRideOffer(
            platform = parserConfig.resolvePlatformName(packageName),
            fareAmount = fare,
            currencySymbol = symbol,
            pickupKm = pickupKm,
            tripKm = tripKm,
            pickupLocation = pickupLoc,
            dropLocation = dropLoc,
            durationMin = durationMin
        )
        return OfferParseDiagnosis(
            offer = parsed,
            failReason = null,
            matchedTriggers = matchedTriggers.take(6),
            extractedFare = fare,
            extractedDistancesKm = distancesKm
        )
    }

    fun normalizeForUnparsedSignature(packageName: String, lines: List<String>): Int {
        val skeleton = lines.take(15).joinToString("|") { line ->
            line.lowercase().replace(Regex("\\d+"), "#").trim()
        }
        return "$packageName|$skeleton".hashCode()
    }

    private fun extractFare(lines: List<String>, cfg: ParserConfig): Pair<Double, String>? {
        for (line in lines) {
            cfg.prefixFareRegex.find(line)?.let { match ->
                val rawSymbol = normalizeCurrency(match.groupValues[1])
                val num = parseAmount(match.groupValues[2])
                if (num != null && num >= 2.0) return num to rawSymbol
            }
            cfg.suffixFareRegex.find(line)?.let { match ->
                val num = parseAmount(match.groupValues[1])
                val rawSymbol = normalizeCurrency(match.groupValues[2])
                if (num != null && num >= 2.0) return num to rawSymbol
            }
        }
        return null
    }

    private fun parseAmount(raw: String): Double? {
        val cleaned = raw.trim()
        val normalized = when {
            cleaned.contains(",") && cleaned.contains(".") -> {
                if (cleaned.lastIndexOf(".") > cleaned.lastIndexOf(",")) {
                    cleaned.replace(",", "")
                } else {
                    cleaned.replace(".", "").replace(",", ".")
                }
            }
            cleaned.matches(Regex("""\d{1,3}(?:,\d{3})+""")) || cleaned.matches(Regex("""\d{1,3}(?:\.\d{3})+""")) -> {
                cleaned.replace(".", "").replace(",", "")
            }
            else -> {
                cleaned.replace(",", ".")
            }
        }
        return normalized.toDoubleOrNull()
    }

    private fun normalizeCurrency(raw: String): String = when (raw.lowercase().trimEnd('.')) {
        "rs", "inr", "₹" -> "₹"
        "rm" -> "RM"
        "s$", "sgd" -> "S$"
        "thb", "฿" -> "฿"
        "vnd", "₫", "đ" -> "₫"
        "php", "₱" -> "₱"
        "rp", "idr" -> "Rp"
        else -> raw.uppercase()
    }

    private fun extractDistancesKm(lines: List<String>, cfg: ParserConfig): List<Double> {
        val result = mutableListOf<Double>()
        for (line in lines) {
            for (match in cfg.distanceRegex.findAll(line)) {
                val rawNum = match.groupValues[1].replace(",", ".").toDoubleOrNull() ?: continue
                val unit = match.groupValues[2].lowercase()
                val km = if (unit == "m") rawNum / 1000.0 else rawNum
                if (km in 0.05..300.0) {
                    result.add(km)
                }
            }
        }
        return result
    }

    private val DURATION_HR_MIN_REGEX = Regex("""(?i)(\d{1,2})\s*(?:h|hrs?|heures?)\s*(?:(\d{1,2})\s*(?:mins?|minutes?|m)?)?\b""")
    private val DURATION_REGEX = Regex("""(?i)(\d{1,3})\s*(?:mins?|minutes?)\b""")

    private fun extractDurationMinutes(lines: List<String>): Int? {
        val found = mutableListOf<Int>()
        for (line in lines) {
            var remaining = line
            DURATION_HR_MIN_REGEX.findAll(line).forEach { match ->
                val hrs = match.groupValues[1].toIntOrNull() ?: 0
                val mins = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
                val total = hrs * 60 + mins
                if (total in 1..360) found.add(total)
                remaining = remaining.replace(match.value, " ")
            }
            for (match in DURATION_REGEX.findAll(remaining)) {
                val mins = match.groupValues[1].toIntOrNull() ?: continue
                if (mins in 1..240) found.add(mins)
            }
        }
        return when {
            found.isEmpty() -> null
            found.size == 1 -> found[0]
            else -> (found[0] + found[1]).coerceAtMost(360)
        }
    }

    private val RAPIDO_ZONE_PREFIX = Regex("""^[A-Za-z0-9 .]+_[A-Z]{2,4}\s*[-–:]\s*""")

    private fun cleanAddressForGeocoding(raw: String): String {
        return raw
            .replace(RAPIDO_ZONE_PREFIX, "")
            .replace("...", "")
            .replace("…", "")
            .trim()
            .trimEnd(',', '-', ' ')
    }

    private fun extractLocations(lines: List<String>, cfg: ParserConfig): Pair<String?, String?> {
        var pickup: String? = null
        var drop: String? = null
        val addressCandidates = mutableListOf<String>()
        var nextRole: String? = null

        for (i in lines.indices) {
            val line = lines[i]
            val lower = line.lowercase().trim()
            when {
                lower == "pickup" || lower == "pick-up" || lower == "pickup:" || lower == "pick-up:" -> {
                    nextRole = "pickup"
                }
                lower == "drop" || lower == "drop-off" || lower == "dropoff" || lower == "drop:" || lower == "drop-off:" || lower == "dropoff:" -> {
                    nextRole = "drop"
                }
                lower.startsWith("pickup:") || lower.startsWith("pick-up:") -> {
                    pickup = cleanAddressForGeocoding(line.substringAfter(":")).takeIf { it.isNotEmpty() }
                    nextRole = null
                }
                lower.startsWith("drop:") || lower.startsWith("drop-off:") || lower.startsWith("dropoff:") || lower.startsWith("to:") -> {
                    drop = cleanAddressForGeocoding(line.substringAfter(":")).takeIf { it.isNotEmpty() }
                    nextRole = null
                }
                looksLikeAddressLine(line, cfg) -> {
                    val cleanedAddr = cleanAddressForGeocoding(line)
                    if (cleanedAddr.length >= 6) {
                        if (nextRole == "pickup" && pickup == null) {
                            pickup = cleanedAddr
                        } else if (nextRole == "drop" && drop == null) {
                            drop = cleanedAddr
                        } else {
                            addressCandidates.add(cleanedAddr)
                        }
                        nextRole = null
                    }
                }
            }
        }

        val richAddresses = addressCandidates.filter { it.contains(",") }
        val pool = if (richAddresses.size >= 2) richAddresses else addressCandidates

        if (pickup == null && pool.isNotEmpty()) {
            pickup = pool.first()
        }
        if (drop == null && pool.size >= 2) {
            drop = pool.last()
        }

        return pickup to drop
    }

    private fun looksLikeAddressLine(line: String, cfg: ParserConfig): Boolean {
        if (line.length < 6 || line.length > 260) return false
        if (cfg.prefixFareRegex.containsMatchIn(line) || cfg.suffixFareRegex.containsMatchIn(line)) return false
        val lower = line.lowercase().trim()
        if (cfg.ignoreUiLabels.any { lower == it || lower == "($it)" || lower.startsWith("$it ") || lower.startsWith("$it -") }) return false
        if (lower.contains("0% tax") || lower.contains("payment") || lower.startsWith("★")) return false
        if (cfg.distanceRegex.containsMatchIn(line) || DURATION_HR_MIN_REGEX.containsMatchIn(line) || DURATION_REGEX.containsMatchIn(line)) return false
        return line.any { it.isLetter() }
    }
}
