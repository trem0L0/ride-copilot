package com.ridecopilot

import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Generates and runs simulated ride/delivery offers (GREEN / ORANGE / RED) for live testing.
 */
object OfferScenarioSimulator {

    fun simulate(
        activity: AppCompatActivity,
        config: ConfigStore,
        historyStore: RideHistoryStore,
        scenario: String,
        onDecisionUpdated: (String) -> Unit,
        onDashboardChanged: () -> Unit
    ) {
        val appCtx = activity.applicationContext
        val activeCfg = RemoteConfigManager.getActiveConfig(appCtx)
        val cur = config.currencySymbol
        val isSimDelivery = config.workMode == ConfigStore.WORK_MODE_DELIVERY
        val effectiveComm = if (isSimDelivery) config.deliveryCommissionPercent else config.commissionPercent
        val effectiveMinKm = if (isSimDelivery) config.deliveryMinNetPerKm else config.minNetPerKm
        val effectiveMinHr = if (isSimDelivery) config.deliveryMinNetPerHour else config.minNetPerHour
        val effectiveMaxPickup = if (isSimDelivery) config.deliveryMaxPickupKm else config.maxPickupKm
        val effectiveMaxTrip = if (isSimDelivery) config.deliveryMaxTripKm else config.maxTripKm
        val commFactor = (1.0 - effectiveComm / 100.0).coerceAtLeast(0.25)

        val baseTarget = if (config.targetLat != null && config.targetLng != null) {
            LatLngPoint(config.targetLat!!, config.targetLng!!)
        } else {
            LatLngPoint(12.9352, 77.6245)
        }
        val current = LatLngPoint(baseTarget.lat + 0.015, baseTarget.lng - 0.012)

        val desiredPickupKm = when (scenario) {
            "GREEN" -> min(config.maxDetourKm * 0.4, effectiveMaxPickup * 0.4).coerceIn(0.2, 1.5)
            "ORANGE" -> min(config.maxDetourKm * 1.35, effectiveMaxPickup * 0.85).coerceAtLeast(0.4)
            else -> max(config.maxDetourKm * 2.4, 2.5)
        }
        val pickupPoint = LatLngPoint(baseTarget.lat + desiredPickupKm / 111.0, baseTarget.lng)

        val tripKm = when (scenario) {
            "GREEN" -> min(if (isSimDelivery) 4.0 else 8.0, (effectiveMaxTrip * 0.6).coerceAtLeast(2.0))
            "ORANGE" -> min(if (isSimDelivery) 5.0 else 6.5, (effectiveMaxTrip * 0.55).coerceAtLeast(2.0))
            else -> min(if (isSimDelivery) 6.5 else 7.5, (effectiveMaxTrip * 0.7).coerceAtLeast(3.0))
        }
        val durationMin = when (scenario) {
            "GREEN" -> min(if (isSimDelivery) 14 else 20, (config.maxDurationMin * 0.5).roundToInt().coerceAtLeast(8))
            "ORANGE" -> min(if (isSimDelivery) 18 else 24, (config.maxDurationMin * 0.65).roundToInt().coerceAtLeast(10))
            else -> min(38, (config.maxDurationMin * 0.9).roundToInt().coerceAtLeast(15))
        }
        val totalKm = max(0.5, desiredPickupKm + tripKm)
        val totalMinWithWait = durationMin + if (isSimDelivery) config.deliveryAvgWaitMin else 0

        val targetNetProfit = when (scenario) {
            "GREEN" -> max(totalKm * effectiveMinKm * 1.28, effectiveMinHr * (totalMinWithWait / 60.0) * 1.25)
            "ORANGE" -> max(totalKm * effectiveMinKm * 0.85, effectiveMinHr * (totalMinWithWait / 60.0) * 0.88)
            else -> totalKm * effectiveMinKm * 0.42
        }
        val fareAmount = (((targetNetProfit + totalKm * config.fuelCostPerKm) / commFactor).coerceAtLeast(15.0)).roundToInt().toDouble()

        val offer = buildOffer(isSimDelivery, scenario, fareAmount, cur, desiredPickupKm, tripKm, durationMin, config.targetDestination)

        val settings = CopilotSettingsFactory.build(
            config = config,
            parserConfig = activeCfg,
            targetPoint = baseTarget,
            targetDestinationOverride = config.targetDestination.ifBlank { "Koramangala" },
            isDelivery = isSimDelivery
        )

        val eval = RouteAndProfitCalculator.evaluate(offer, settings, current, pickupPoint)
        val shouldShowByFilter = OfferDispatcher.matchesAlertFilter(config.alertFilterMode, eval.verdict)
        val overlayOk = Settings.canDrawOverlays(activity)
        val bannerShown = shouldShowByFilter && overlayOk

        RemoteLogUploader.sendUserActionEvent(
            appCtx,
            "SimulateOfferClicked",
            mapOf(
                "scenario" to scenario,
                "verdict" to eval.verdict.name,
                "filter_mode" to config.alertFilterMode,
                "passed_filter" to shouldShowByFilter,
                "overlay_ok" to overlayOk
            )
        )
        config.lastDecisionSummary = "${eval.headline}\n${eval.subtitle}"
        onDecisionUpdated(config.lastDecisionSummary)

        val filterNote = if (shouldShowByFilter) {
            "Simulated test · ${eval.filterReason ?: "matches all rules"}"
        } else {
            "Simulated · Filtered out by ${config.alertFilterMode}"
        }

        val saved = historyStore.recordOffer(
            eval = eval,
            dropLocation = offer.dropLocation ?: settings.targetDestination,
            currencySymbol = settings.currencySymbol,
            accepted = false,
            pickupLocation = offer.pickupLocation ?: "",
            mapsDestination = settings.targetDestination,
            bannerShown = bannerShown,
            filterNote = filterNote
        )

        onDashboardChanged()

        if (!shouldShowByFilter) {
            val msg = "Filtered out by your active alert filter (${config.alertFilterMode}) — logged to feed"
            Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
            return
        }

        if (config.soundChimesEnabled) {
            OfferSoundPlayer.playForVerdict(activity, eval.verdict)
        }

        if (overlayOk) {
            OfferOverlayService.show(
                context = activity,
                eval = eval,
                speak = config.voiceAlertsEnabled,
                entryId = saved.id,
                currencySymbol = settings.currencySymbol
            )
        } else {
            BannerPreviewDialog.show(
                activity = activity,
                eval = eval,
                currencySymbol = settings.currencySymbol,
                noteText = "Saved to Live Offer Feed · Enable Overlay permission in Settings to float this live over Google Maps.",
                onLogClick = {
                    historyStore.markAcceptedById(saved.id)
                    onDashboardChanged()
                    Toast.makeText(activity, AppStrings.rideLoggedToast(config.appLanguage), Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    private fun buildOffer(
        isDelivery: Boolean,
        scenario: String,
        fareAmount: Double,
        cur: String,
        pickupKm: Double,
        tripKm: Double,
        durationMin: Int,
        targetDest: String
    ): ParsedRideOffer = if (isDelivery) {
        when (scenario) {
            "GREEN" -> ParsedRideOffer("Swiggy", fareAmount, cur, pickupKm, tripKm, "Meghana Foods, Indiranagar", targetDest.ifBlank { "Koramangala" }, durationMin, category = OfferCategory.FOOD_DELIVERY)
            "ORANGE" -> ParsedRideOffer("Zomato", fareAmount, cur, pickupKm, tripKm, "Fresh Box, HSR Layout", "BTM Layout", durationMin, category = OfferCategory.FOOD_DELIVERY, isCod = true)
            else -> ParsedRideOffer("Shadowfax", fareAmount, cur, pickupKm, tripKm, "Wazwan Legacy (Toing)", "Yelahanka", durationMin, category = OfferCategory.FOOD_DELIVERY, isHighWaitTime = true)
        }
    } else {
        when (scenario) {
            "GREEN" -> ParsedRideOffer("Rapido", fareAmount, cur, pickupKm, tripKm, "Indiranagar", targetDest.ifBlank { "Koramangala" }, durationMin)
            "ORANGE" -> ParsedRideOffer("Ola", fareAmount, cur, pickupKm, tripKm, "HSR Layout", "BTM Layout", durationMin)
            else -> ParsedRideOffer("Uber", fareAmount, cur, pickupKm, tripKm, "MG Road", "Yelahanka", durationMin)
        }
    }
}
