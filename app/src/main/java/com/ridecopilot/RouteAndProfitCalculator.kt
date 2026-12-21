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
    val maxDurationMin: Int = 45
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
    val commissionAmount: Double = 0.0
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
        val durationMin = offer.durationMin
        val netPerHour = durationMin?.takeIf { it > 0 }?.let { netProfit / (it / 60.0) }

        val pickupTooFar = effectivePickupKm > settings.maxPickupKm
        val tripTooLong = offer.tripKm > settings.maxTripKm
        val durationTooLong = durationMin != null && durationMin > settings.maxDurationMin

        val goodPay = netPerKm >= settings.minNetPerKm
        val acceptablePay = netPerKm >= settings.minNetPerKm * 0.72
        val goodHourly = netPerHour == null || settings.minNetPerHour <= 0.0 || netPerHour >= settings.minNetPerHour
        val acceptableHourly = netPerHour == null || settings.minNetPerHour <= 0.0 || netPerHour >= settings.minNetPerHour * 0.75

        val hasDestination = settings.targetPoint != null && destToPickupKm != null
        val nearMapsDest = if (hasDestination) destToPickupKm!! <= settings.maxDetourKm else true
        val slightlyFarFromDest = if (hasDestination) destToPickupKm!! <= settings.maxDetourKm * 1.8 else false

        val verdict = when {
            pickupTooFar || tripTooLong || durationTooLong -> DecisionVerdict.DECLINE
            goodPay && goodHourly && nearMapsDest -> DecisionVerdict.ACCEPT
            (goodPay && goodHourly && slightlyFarFromDest) || (acceptablePay && acceptableHourly && nearMapsDest) -> DecisionVerdict.MAYBE
            else -> DecisionVerdict.DECLINE
        }

        val cur = settings.currencySymbol
        val netPerKmRounded = (netPerKm * 10.0).roundToInt() / 10.0
        val netProfitRounded = netProfit.roundToInt()
        val totalKmRounded = (totalKm * 10.0).roundToInt() / 10.0

        val filterReason: String? = when {
            pickupTooFar -> "Pickup too far (${formatKm(effectivePickupKm)} > ${formatKm(settings.maxPickupKm)} km)"
            tripTooLong -> "Trip too long (${formatKm(offer.tripKm)} > ${formatKm(settings.maxTripKm)} km)"
            durationTooLong -> "Heavy traffic / too long (${durationMin} min > ${settings.maxDurationMin} min)"
            verdict == DecisionVerdict.ACCEPT -> null
            hasDestination && !slightlyFarFromDest -> "Pickup far from Maps dest (${formatKm(destToPickupKm!!)} > ${formatKm(settings.maxDetourKm)} km)"
            !acceptablePay -> "Low pay ($netPerKmRounded $cur/km < target ${formatKm(settings.minNetPerKm)})"
            !acceptableHourly && netPerHour != null -> "Low hourly pay ($cur${netPerHour.roundToInt()}/h < target $cur${settings.minNetPerHour.roundToInt()})"
            hasDestination && !nearMapsDest && slightlyFarFromDest -> "Slight detour from Maps (${formatKm(destToPickupKm!!)} km)"
            !goodPay -> "Borderline pay ($netPerKmRounded $cur/km vs target ${formatKm(settings.minNetPerKm)})"
            !goodHourly && netPerHour != null -> "Borderline hourly ($cur${netPerHour.roundToInt()}/h vs $cur${settings.minNetPerHour.roundToInt()})"
            else -> "Below target criteria"
        }

        val routeLabel = when {
            filterReason != null -> filterReason
            destToPickupKm == null -> "Google Maps destination not set"
            destToPickupKm <= 0.5 -> "Pickup right at Maps dest (${formatKm(destToPickupKm)} km)"
            destToPickupKm <= settings.maxDetourKm -> "Pickup near Maps dest (${formatKm(destToPickupKm)} km)"
            else -> "Pickup ${formatKm(destToPickupKm)} km from Maps dest"
        }

        val timeChunk = if (durationMin != null && netPerHour != null) {
            " · $cur${netPerHour.roundToInt()}/h ($durationMin min)"
        } else {
            ""
        }

        val headline = when (verdict) {
            DecisionVerdict.ACCEPT -> "ACCEPT · ${offer.platform}"
            DecisionVerdict.MAYBE -> "MAYBE · ${offer.platform}"
            DecisionVerdict.DECLINE -> "DECLINE · ${offer.platform}"
        }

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
        val voiceText = "$voiceVerdict, ${netPerKm.roundToInt()} per kilometer$voiceRoute"

        return OfferEvaluation(
            verdict = verdict,
            platform = offer.platform,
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
            commissionAmount = commissionAmount
        )
    }

    fun computePickupDistanceFromDest(
        pickupPoint: LatLngPoint?,
        mapsDestinationPoint: LatLngPoint?
    ): Double? {
        if (mapsDestinationPoint == null || pickupPoint == null) return null
        return GeoHelper.distanceKm(mapsDestinationPoint, pickupPoint)
    }

    private fun formatKm(km: Double): String {
        val rounded = (km * 10.0).roundToInt() / 10.0
        return rounded.toString()
    }
}
