package com.ridecopilot

enum class OfferCategory {
    RIDE,
    FOOD_DELIVERY,
    PARCEL,
    GROCERY;

    val isDelivery: Boolean
        get() = this != RIDE
}

data class ParsedRideOffer(
    val platform: String,
    val fareAmount: Double,
    val currencySymbol: String?,
    val pickupKm: Double,
    val tripKm: Double,
    val pickupLocation: String?,
    val dropLocation: String?,
    val durationMin: Int? = null,
    val category: OfferCategory = OfferCategory.RIDE,
    val pickupEtaMin: Int? = null,
    val isBatched: Boolean = false,
    val isHighWaitTime: Boolean = false,
    val isCod: Boolean = false,
    val extraTipAmount: Double = 0.0,
    val isBoost: Boolean = false,
    val paymentMode: String? = null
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

        val fareResult = extractFare(cleaned, parserConfig)
        val distancesKm = extractDistancesKm(cleaned, parserConfig)
        if (fareResult == null) {
            return OfferParseDiagnosis(
                offer = null,
                failReason = "no_fare_matched",
                matchedTriggers = matchedTriggers.take(6),
                extractedFare = null,
                extractedDistancesKm = distancesKm
            )
        }

        val fare = fareResult.totalFare
        val symbol = fareResult.symbol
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
        val (durationMin, pickupEtaMin) = extractDurationAndPickupEta(cleaned)
        val category = detectOfferCategory(packageName, cleaned, joinedLower, parserConfig)
        val isBatched = joinedLower.contains("2 pickup") ||
            joinedLower.contains("3 pickup") ||
            joinedLower.contains("multi-order") ||
            joinedLower.contains("multi order") ||
            joinedLower.contains("batched")
        val isHighWaitTime = joinedLower.contains("high wait time") ||
            joinedLower.contains("long wait")
        val isCod = cleaned.any { it.equals("cod", ignoreCase = true) } ||
            joinedLower.contains("cash on delivery") ||
            joinedLower.contains("cash to collect")
        val isBoost = Regex("\\b(bike\\s+saver|bike\\s+boost|saver|boost)\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(joinedLower)
        val hasCash = isCod || Regex("\\b(cash|cash\\s+payment)\\b", RegexOption.IGNORE_CASE).containsMatchIn(joinedLower)
        val hasOnline = Regex("\\b(upi|online|prepaid|wallet|online\\s+payment)\\b", RegexOption.IGNORE_CASE).containsMatchIn(joinedLower)
        val paymentMode = when {
            hasCash && !hasOnline -> "CASH"
            hasOnline && !hasCash -> "ONLINE"
            else -> null
        }

        val parsed = ParsedRideOffer(
            platform = parserConfig.resolvePlatformName(packageName),
            fareAmount = fare,
            currencySymbol = symbol,
            pickupKm = pickupKm,
            tripKm = tripKm,
            pickupLocation = pickupLoc,
            dropLocation = dropLoc,
            durationMin = durationMin,
            category = category,
            pickupEtaMin = pickupEtaMin,
            isBatched = isBatched,
            isHighWaitTime = isHighWaitTime,
            isCod = isCod,
            extraTipAmount = fareResult.extraTip,
            isBoost = isBoost,
            paymentMode = paymentMode
        )
        return OfferParseDiagnosis(
            offer = parsed,
            failReason = null,
            matchedTriggers = matchedTriggers.take(6),
            extractedFare = fare,
            extractedDistancesKm = distancesKm
        )
    }

    /**
     * When a screen shows multiple offer cards simultaneously (e.g., LoadShare "Orders Near You"
     * or Rapido multi-order queue), parse each card in isolation and return the top valid card
     * so fares and distances never bleed across cards.
     */
    fun parseBestCard(
        packageName: String,
        cardLineGroups: List<List<String>>,
        parserConfig: ParserConfig = ParserConfig.DEFAULT
    ): ParsedRideOffer? {
        for (cardLines in cardLineGroups) {
            val parsed = parse(packageName, cardLines, parserConfig)
            if (parsed != null) return parsed
        }
        return null
    }

    fun normalizeForUnparsedSignature(packageName: String, lines: List<String>): Int {
        val skeleton = lines.take(15).joinToString("|") { line ->
            line.lowercase().replace(Regex("\\d+"), "#").trim()
        }
        return "$packageName|$skeleton".hashCode()
    }

    private data class FareExtraction(
        val totalFare: Double,
        val symbol: String,
        val extraTip: Double = 0.0
    )

    private val PLUS_BONUS_FARE_REGEX = Regex(
        """(?i)(₹|rs\.?|inr|rm|s\$|sgd|thb|฿|php|₱|rp|idr|\$|€|£)\s*(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:[.,]\d{1,3})?)\s*\+\s*(?:₹|rs\.?|inr|rm|s\$|sgd|thb|฿|php|₱|rp|idr|\$|€|£)?\s*(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:[.,]\d{1,3})?)"""
    )
    private val EXTRA_TIP_BANNER_REGEX = Regex(
        """(?i)(?:customer\s+added|extra)\s*(₹|rs\.?|inr|\$|€|£)\s*(\d+(?:[.,]\d{1,2})?)"""
    )

    private fun extractFare(lines: List<String>, cfg: ParserConfig): FareExtraction? {
        var baseFare: Double? = null
        var bonusOnBaseLine = 0.0
        var symbol: String? = null
        var extraTip = 0.0

        for (line in lines) {
            val lower = line.lowercase()
            if (lower.contains("surge") || lower.contains("includes") || lower.contains("0% tax")) {
                continue
            }
            val tipMatch = EXTRA_TIP_BANNER_REGEX.find(line)
            if (tipMatch != null) {
                val tipVal = parseAmount(tipMatch.groupValues[2])
                if (tipVal != null && tipVal > 0.0) {
                    extraTip = maxOf(extraTip, tipVal)
                }
                continue
            }
            if (baseFare == null) {
                PLUS_BONUS_FARE_REGEX.find(line)?.let { plusMatch ->
                    val rawSym = normalizeCurrency(plusMatch.groupValues[1])
                    val base = parseAmount(plusMatch.groupValues[2])
                    val bonus = parseAmount(plusMatch.groupValues[3])
                    if (base != null && base >= 2.0 && bonus != null && bonus >= 0.0) {
                        baseFare = base + bonus
                        bonusOnBaseLine = bonus
                        symbol = rawSym
                    }
                }
            }
            if (baseFare == null) {
                cfg.prefixFareRegex.find(line)?.let { match ->
                    val rawSymbol = normalizeCurrency(match.groupValues[1])
                    val num = parseAmount(match.groupValues[2])
                    if (num != null && num >= 2.0) {
                        baseFare = num
                        symbol = rawSymbol
                    }
                }
            }
            if (baseFare == null) {
                cfg.suffixFareRegex.find(line)?.let { match ->
                    val num = parseAmount(match.groupValues[1])
                    val rawSymbol = normalizeCurrency(match.groupValues[2])
                    if (num != null && num >= 2.0) {
                        baseFare = num
                        symbol = rawSymbol
                    }
                }
            }
        }

        val resolvedBase = baseFare ?: return null
        val resolvedSym = symbol ?: "₹"
        // Avoid double counting if the tip banner repeats the exact bonus already summed in `base + bonus`
        val tipToAdd = if (extraTip > 0.0 && kotlin.math.abs(extraTip - bonusOnBaseLine) > 0.01) extraTip else 0.0
        return FareExtraction(
            totalFare = resolvedBase + tipToAdd,
            symbol = resolvedSym,
            extraTip = extraTip
        )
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
    private val DURATION_AWAY_REGEX = Regex("""(?i)(\d{1,3})\s*(?:mins?|minutes?)\s+away\b""")
    private val DURATION_REGEX = Regex("""(?i)(\d{1,3})\s*(?:mins?|minutes?)\b""")

    private fun extractDurationAndPickupEta(lines: List<String>): Pair<Int?, Int?> {
        val tripDurations = mutableListOf<Int>()
        var pickupEta: Int? = null
        for (line in lines) {
            var remaining = line
            DURATION_AWAY_REGEX.findAll(line).forEach { match ->
                val mins = match.groupValues[1].toIntOrNull()
                if (mins != null && mins in 1..120 && pickupEta == null) {
                    pickupEta = mins
                }
                remaining = remaining.replace(match.value, " ")
            }
            DURATION_HR_MIN_REGEX.findAll(remaining).forEach { match ->
                val hrs = match.groupValues[1].toIntOrNull() ?: 0
                val mins = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
                val total = hrs * 60 + mins
                if (total in 1..360) tripDurations.add(total)
                remaining = remaining.replace(match.value, " ")
            }
            for (match in DURATION_REGEX.findAll(remaining)) {
                val mins = match.groupValues[1].toIntOrNull() ?: continue
                if (mins in 1..240) tripDurations.add(mins)
            }
        }
        val totalDuration = when {
            tripDurations.size >= 2 -> (tripDurations[0] + tripDurations[1]).coerceAtMost(360)
            tripDurations.size == 1 && pickupEta != null -> (pickupEta!! + tripDurations[0]).coerceAtMost(360)
            tripDurations.size == 1 -> tripDurations[0]
            else -> null
        }
        return totalDuration to pickupEta
    }

    private fun detectOfferCategory(
        packageName: String,
        lines: List<String>,
        joinedLower: String,
        cfg: ParserConfig
    ): OfferCategory {
        val pkgLower = packageName.lowercase()
        if (pkgLower.contains("blinkit") || pkgLower.contains("zepto") || joinedLower.contains("instamart")) {
            return OfferCategory.GROCERY
        }
        val hasParcelPill = lines.any { it.equals("parcel", ignoreCase = true) }
        if (hasParcelPill || pkgLower.contains("porter")) {
            return OfferCategory.PARCEL
        }
        if (cfg.isDeliveryPackage(packageName)) {
            return OfferCategory.FOOD_DELIVERY
        }
        if (pkgLower.contains("rapido")) {
            val hasDeliveryPill = lines.any {
                it.equals("delivery", ignoreCase = true) ||
                    it.equals("ownly", ignoreCase = true) ||
                    it.equals("food", ignoreCase = true) ||
                    it.equals("food delivery", ignoreCase = true)
            }
            val hasRidePill = lines.any {
                it.equals("bike", ignoreCase = true) ||
                    it.equals("bike boost", ignoreCase = true) ||
                    it.equals("auto", ignoreCase = true) ||
                    it.equals("cab", ignoreCase = true)
            }
            if (hasDeliveryPill && !hasRidePill) {
                return OfferCategory.FOOD_DELIVERY
            }
        }
        return OfferCategory.RIDE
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
                lower == "pickup" || lower == "pick-up" || lower == "pick up" ||
                    lower == "pickup:" || lower == "pick-up:" ||
                    lower == "pickup food" || lower == "pickup order" ||
                    lower == "2 pickup details" -> {
                    nextRole = "pickup"
                }
                lower == "drop" || lower == "drop-off" || lower == "dropoff" || lower == "drop:" || lower == "drop-off:" || lower == "dropoff:" -> {
                    nextRole = "drop"
                }
                lower.startsWith("pickup:") || lower.startsWith("pick-up:") -> {
                    val after = cleanAddressForGeocoding(line.substringAfter(":"))
                    if (looksLikeAddressLine(after, cfg)) {
                        pickup = after
                    }
                    nextRole = null
                }
                lower.startsWith("drop:") || lower.startsWith("drop-off:") || lower.startsWith("dropoff:") || lower.startsWith("to:") -> {
                    val after = cleanAddressForGeocoding(line.substringAfter(":"))
                    if (looksLikeAddressLine(after, cfg)) {
                        drop = after
                    }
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
