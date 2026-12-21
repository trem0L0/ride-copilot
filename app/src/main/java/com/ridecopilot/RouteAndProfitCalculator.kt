package com.ridecopilot

import kotlin.math.max
import kotlin.math.roundToInt

enum class DecisionVerdict {
    ACCEPT,
    MAYBE,
    DECLINE
}

data class CopilotSettings(
    val currencySymbol: String,
    val fuelCostPerKm: Double,
    val commissionPercent: Double,
    val minNetPerKm: Double,
    val maxDetourKm: Double,
    val targetDestination: String,
    val targetPoint: LatLngPoint?,
    val minNetPerHour: Double = 180.0,
    val maxPickupKm: Double = 3.5,
    val maxTripKm: Double = 25.0,
    val maxDurationMin: Int = 45,
    val maybePayRatio: Double = 0.72,
    val maybeHourlyRatio: Double = 0.75,
    val maybeDetourMultiplier: Double = 1.8,
    val appLanguage: String = "en",
    val avgWaitMin: Int = 0,
    val goToKeywords: List<String> = emptyList(),
    val goToAnyAfterKm: Double = 0.0,
    val blockedPickupWords: List<String> = emptyList(),
    val blockedDropWords: List<String> = emptyList(),
    val minFareAmount: Double = 0.0,
    val maxFareAmount: Double = 0.0,
    val acceptBoostOffers: Boolean = true,
    val paymentFilterMode: String = ConfigStore.PAYMENT_FILTER_ALL
)

data class OfferEvaluation(
    val verdict: DecisionVerdict,
    val platform: String,
    val grossFare: Double,
    val netProfit: Double,
    val totalKm: Double,
    val netPerKm: Double,
    val detourKm: Double?,
    val headline: String,
    val subtitle: String,
    val voiceText: String,
    val estimatedMinutes: Int? = null,
    val netPerHour: Double? = null,
    val filterReason: String? = null,
    val fuelCost: Double = 0.0,
    val commissionAmount: Double = 0.0,
    val effectivePickupKm: Double = 0.0
)

object RouteAndProfitCalculator {

    fun evaluate(
        offer: ParsedRideOffer,
        settings: CopilotSettings,
        currentPoint: LatLngPoint?,
        pickupPoint: LatLngPoint?
    ): OfferEvaluation {
        val destToPickupKm = computePickupDistanceFromDest(pickupPoint, settings.targetPoint)
        val effectivePickupKm = destToPickupKm ?: offer.pickupKm
        val totalKm = max(0.5, effectivePickupKm + offer.tripKm)
        val commissionAmount = offer.fareAmount * (settings.commissionPercent / 100.0)
        val afterCommission = offer.fareAmount - commissionAmount
        val fuelCost = totalKm * settings.fuelCostPerKm
        val netProfit = afterCommission - fuelCost
        val netPerKm = netProfit / totalKm

        val detourKm = destToPickupKm
        val waitPenaltyMin = if (offer.category.isDelivery) {
            val baseWait = when (offer.category) {
                OfferCategory.FOOD_DELIVERY -> settings.avgWaitMin
                OfferCategory.GROCERY, OfferCategory.PARCEL -> settings.avgWaitMin / 2
                OfferCategory.RIDE -> 0
            }
            val highWaitExtra = if (offer.isHighWaitTime) 12 else 0
            val batchedExtra = if (offer.isBatched) 8 else 0
            baseWait + highWaitExtra + batchedExtra
        } else {
            0
        }
        val baseDriveMin: Int? = when {
            offer.durationMin != null -> offer.durationMin
            offer.category.isDelivery && offer.pickupEtaMin != null ->
                offer.pickupEtaMin + (offer.tripKm * 3.0).roundToInt().coerceAtLeast(3)
            offer.category.isDelivery && waitPenaltyMin > 0 ->
                (totalKm * 3.2).roundToInt().coerceAtLeast(5)
            else -> null
        }
        val durationMin = baseDriveMin?.let { it + waitPenaltyMin }
        val netPerHour = durationMin?.takeIf { it > 0 }?.let { netProfit / (it / 60.0) }

        val pickupTooFar = effectivePickupKm > settings.maxPickupKm
        val tripTooLong = offer.tripKm > settings.maxTripKm
        val durationTooLong = durationMin != null && durationMin > settings.maxDurationMin

        val blockedPickupHit = findMatchingKeyword(offer.pickupLocation, settings.blockedPickupWords)
        val blockedDropHit = findMatchingKeyword(offer.dropLocation, settings.blockedDropWords)
        val boostBlocked = !settings.acceptBoostOffers && offer.isBoost
        val paymentBlocked = when (settings.paymentFilterMode) {
            ConfigStore.PAYMENT_FILTER_CASH_ONLY -> offer.paymentMode == "ONLINE"
            ConfigStore.PAYMENT_FILTER_ONLINE_ONLY -> offer.paymentMode == "CASH"
            else -> false
        }
        val fareBelowMin = settings.minFareAmount > 0.0 && offer.fareAmount < settings.minFareAmount
        val fareAboveMax = settings.maxFareAmount > 0.0 && offer.fareAmount > settings.maxFareAmount

        val hasGoToKeywords = settings.goToKeywords.isNotEmpty()
        val goToLongTripBypass = hasGoToKeywords && settings.goToAnyAfterKm > 0.0 && offer.tripKm >= settings.goToAnyAfterKm
        val goToMatchedWord = if (hasGoToKeywords) {
            findMatchingKeyword(offer.dropLocation, settings.goToKeywords)
                ?: if (offer.dropLocation.isNullOrBlank()) findMatchingKeyword(offer.pickupLocation, settings.goToKeywords) else null
        } else null
        val goToMismatch = hasGoToKeywords && goToMatchedWord == null && !goToLongTripBypass

        val goodPay = netPerKm >= settings.minNetPerKm
        val acceptablePay = netPerKm >= settings.minNetPerKm * settings.maybePayRatio
        val goodHourly = netPerHour == null || settings.minNetPerHour <= 0.0 || netPerHour >= settings.minNetPerHour
        val acceptableHourly = netPerHour == null || settings.minNetPerHour <= 0.0 || netPerHour >= settings.minNetPerHour * settings.maybeHourlyRatio

        val hasDestination = settings.targetPoint != null && destToPickupKm != null
        val nearMapsDest = if (hasDestination) destToPickupKm!! <= settings.maxDetourKm else true
        val slightlyFarFromDest = if (hasDestination) destToPickupKm!! <= settings.maxDetourKm * settings.maybeDetourMultiplier else false

        val hardBlocked = blockedPickupHit != null ||
            blockedDropHit != null ||
            boostBlocked ||
            paymentBlocked ||
            fareBelowMin ||
            fareAboveMax ||
            goToMismatch ||
            pickupTooFar ||
            tripTooLong ||
            durationTooLong

        val verdict = when {
            hardBlocked -> DecisionVerdict.DECLINE
            goodPay && goodHourly && nearMapsDest -> DecisionVerdict.ACCEPT
            (goodPay && goodHourly && slightlyFarFromDest) || (acceptablePay && acceptableHourly && nearMapsDest) -> DecisionVerdict.MAYBE
            else -> DecisionVerdict.DECLINE
        }

        val cur = settings.currencySymbol
        val lang = settings.appLanguage
        val netPerKmRounded = (netPerKm * 10.0).roundToInt() / 10.0
        val netProfitRounded = netProfit.roundToInt()
        val totalKmRounded = (totalKm * 10.0).roundToInt() / 10.0

        val filterReason: String? = when {
            blockedDropHit != null -> "Blocked drop zone (\"$blockedDropHit\")"
            blockedPickupHit != null -> "Blocked pickup zone (\"$blockedPickupHit\")"
            boostBlocked -> "Boost / Saver offer disabled"
            paymentBlocked -> if (settings.paymentFilterMode == ConfigStore.PAYMENT_FILTER_CASH_ONLY) {
                "Online payment filtered out"
            } else {
                "Cash payment filtered out"
            }
            fareBelowMin -> "Fare below min ($cur${offer.fareAmount.roundToInt()} < $cur${settings.minFareAmount.roundToInt()})"
            fareAboveMax -> "Fare above max ($cur${offer.fareAmount.roundToInt()} > $cur${settings.maxFareAmount.roundToInt()})"
            goToMismatch -> "Outside Go-To zones (${settings.goToKeywords.take(2).joinToString("/")})"
            pickupTooFar -> "Pickup too far (${formatKm(effectivePickupKm)} > ${formatKm(settings.maxPickupKm)} km)"
            tripTooLong -> "Trip too long (${formatKm(offer.tripKm)} > ${formatKm(settings.maxTripKm)} km)"
            durationTooLong -> "Heavy traffic / too long (${durationMin} min > ${settings.maxDurationMin} min)"
            verdict == DecisionVerdict.ACCEPT -> null
            hasDestination && !slightlyFarFromDest -> "Pickup far from Maps dest (${formatKm(destToPickupKm!!)} > ${formatKm(settings.maxDetourKm)} km)"
            !acceptablePay -> "Low pay ($netPerKmRounded $cur/km < target ${formatKm(settings.minNetPerKm)})"
            !acceptableHourly -> "Low hourly pay ($cur${netPerHour.roundToInt()}/h < target $cur${settings.minNetPerHour.roundToInt()})"
            hasDestination && !nearMapsDest && slightlyFarFromDest -> "Slight detour from Maps (${formatKm(destToPickupKm!!)} km)"
            !goodPay -> "Borderline pay ($netPerKmRounded $cur/km vs target ${formatKm(settings.minNetPerKm)})"
            !goodHourly -> "Borderline hourly ($cur${netPerHour.roundToInt()}/h vs $cur${settings.minNetPerHour.roundToInt()})"
            else -> "Below target criteria"
        }

        val displayPlatform = when {
            offer.platform.equals("Rapido", ignoreCase = true) && offer.category == OfferCategory.FOOD_DELIVERY -> "Rapido Delivery"
            offer.platform.equals("Rapido", ignoreCase = true) && offer.category == OfferCategory.PARCEL -> "Rapido Parcel"
            offer.platform.equals("Swiggy", ignoreCase = true) && offer.category == OfferCategory.GROCERY -> "Swiggy Instamart"
            else -> offer.platform
        }

        val deliveryTags = buildList {
            if (offer.isHighWaitTime) add("High Wait")
            if (offer.isBatched) add("2 Pickups")
            if (offer.isCod) add("COD")
        }.joinToString(" · ")
        val tagPrefix = if (deliveryTags.isNotEmpty()) "[$deliveryTags] " else ""

        val routeLabel = when {
            filterReason != null -> "$tagPrefix$filterReason"
            goToMatchedWord != null -> "${tagPrefix}Matches Go-To zone \"$goToMatchedWord\""
            goToLongTripBypass -> "${tagPrefix}Long trip (${formatKm(offer.tripKm)} km ≥ ${formatKm(settings.goToAnyAfterKm)} km Go-To bypass)"
            destToPickupKm == null && deliveryTags.isNotEmpty() -> deliveryTags
            destToPickupKm == null -> "Google Maps destination not set"
            destToPickupKm <= 0.5 -> "${tagPrefix}Pickup right at Maps dest (${formatKm(destToPickupKm)} km)"
            destToPickupKm <= settings.maxDetourKm -> "${tagPrefix}Pickup near Maps dest (${formatKm(destToPickupKm)} km)"
            else -> "${tagPrefix}Pickup ${formatKm(destToPickupKm)} km from Maps dest"
        }

        val timeChunk = if (durationMin != null && netPerHour != null) {
            " · $cur${netPerHour.roundToInt()}/h ($durationMin min)"
        } else {
            ""
        }

        val headline = formatHeadline(verdict, displayPlatform, lang)
        val subtitle = "$netPerKmRounded $cur/km net$timeChunk · Profit $netProfitRounded $cur ($totalKmRounded km)\n$routeLabel"

        val voiceVerdict = when (verdict) {
            DecisionVerdict.ACCEPT -> "Accept"
            DecisionVerdict.MAYBE -> "Maybe"
            DecisionVerdict.DECLINE -> "Decline"
        }
        val voiceRoute = when {
            filterReason != null -> ", $filterReason"
            destToPickupKm == null -> ""
            destToPickupKm <= settings.maxDetourKm -> ", pickup ${formatKm(destToPickupKm)} km from destination"
            else -> ", pickup too far, ${formatKm(destToPickupKm)} km from destination"
        }
        val fallbackVoice = "$voiceVerdict, ${netPerKm.roundToInt()} per kilometer$voiceRoute"
        val voiceText = AppStrings.spokenAdvice(lang, verdict, netProfit, netPerKm, fallbackVoice)

        return OfferEvaluation(
            verdict = verdict,
            platform = displayPlatform,
            grossFare = offer.fareAmount,
            netProfit = netProfit,
            totalKm = totalKm,
            netPerKm = netPerKm,
            detourKm = detourKm,
            headline = headline,
            subtitle = subtitle,
            voiceText = voiceText,
            estimatedMinutes = durationMin,
            netPerHour = netPerHour,
            filterReason = filterReason,
            fuelCost = fuelCost,
            commissionAmount = commissionAmount,
            effectivePickupKm = effectivePickupKm
        )
    }

    fun formatHeadline(verdict: DecisionVerdict, platform: String, lang: String = "en"): String {
        if (lang == "en") {
            return when (verdict) {
                DecisionVerdict.ACCEPT -> "ACCEPT · $platform"
                DecisionVerdict.MAYBE -> "MAYBE · $platform"
                DecisionVerdict.DECLINE -> "DECLINE · $platform"
            }
        }
        val word = AppStrings.verdictHeadlineWord(lang, verdict)
        return "$word · $platform"
    }

    fun computePickupDistanceFromDest(
        pickupPoint: LatLngPoint?,
        mapsDestinationPoint: LatLngPoint?
    ): Double? {
        if (mapsDestinationPoint == null || pickupPoint == null) return null
        return GeoHelper.distanceKm(mapsDestinationPoint, pickupPoint)
    }

    private fun findMatchingKeyword(text: String?, keywords: List<String>): String? {
        if (text.isNullOrBlank() || keywords.isEmpty()) return null
        val lower = text.lowercase()
        return keywords.firstOrNull { kw -> kw.isNotBlank() && lower.contains(kw.lowercase()) }
    }

    private fun formatKm(km: Double): String {
        val rounded = (km * 10.0).roundToInt() / 10.0
        return rounded.toString()
    }
}
