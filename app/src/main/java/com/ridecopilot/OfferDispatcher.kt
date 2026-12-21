package com.ridecopilot

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import java.util.concurrent.Executors

object OfferDispatcher {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var lastOfferSignature: String? = null

    @Volatile
    private var lastOfferTimeMs: Long = 0L

    fun processLines(
        context: Context,
        sourceLabel: String,
        packageName: String,
        lines: List<String>
    ) {
        val appCtx = context.applicationContext
        val config = ConfigStore(appCtx)
        if (!config.copilotEnabled) return

        val cleaned = lines.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) return

        val parserConfig = RemoteConfigManager.getActiveConfig(appCtx)
        if (!BillingManager.hasActiveAccess(config, parserConfig.billing)) return
        val offer = RideOfferParser.parse(packageName, cleaned, parserConfig)

        if (offer == null) {
            if (cleaned.size >= 2) {
                config.appendDebugCapture("$sourceLabel (unparsed)", packageName, cleaned)
                RemoteLogUploader.uploadCapture(
                    appCtx, "$sourceLabel (unparsed)", packageName, cleaned, null, parserConfig.configVersion
                )
            }
            return
        }

        val signature = "${offer.platform}|${offer.fareAmount}|${offer.pickupKm}|${offer.tripKm}|${offer.pickupLocation}|${offer.dropLocation}"
        val now = System.currentTimeMillis()
        if (signature == lastOfferSignature && (now - lastOfferTimeMs) < 8_000L) {
            return
        }
        lastOfferSignature = signature
        lastOfferTimeMs = now

        config.appendDebugCapture("$sourceLabel (OK)", packageName, cleaned)
        RemoteLogUploader.uploadCapture(
            appCtx, "$sourceLabel (OK)", packageName, cleaned, offer, parserConfig.configVersion
        )

        executor.execute {
            val evalStartMs = System.currentTimeMillis()
            val targetPoint = when {
                config.targetLat != null && config.targetLng != null ->
                    LatLngPoint(config.targetLat!!, config.targetLng!!)
                config.targetDestination.isNotBlank() ->
                    GeoHelper.geocodeAddress(appCtx, config.targetDestination)
                else -> null
            }

            val currentPoint = GeoHelper.getLastKnownLocation(appCtx)
            val pickupPoint = offer.pickupLocation?.let { GeoHelper.geocodeAddress(appCtx, it) }

            val settings = CopilotSettings(
                currencySymbol = offer.currencySymbol ?: config.currencySymbol,
                fuelCostPerKm = config.fuelCostPerKm,
                commissionPercent = config.commissionPercent,
                minNetPerKm = config.minNetPerKm,
                maxDetourKm = config.maxDetourKm,
                targetDestination = config.targetDestination,
                targetPoint = targetPoint,
                minNetPerHour = config.minNetPerHour,
                maxPickupKm = config.maxPickupKm,
                maxTripKm = config.maxTripKm,
                maxDurationMin = config.maxDurationMin
            )

            val eval = RouteAndProfitCalculator.evaluate(offer, settings, currentPoint, pickupPoint)
            config.lastDecisionSummary = "${eval.headline}\n${eval.subtitle}"

            val shouldShowBanner = when (config.alertFilterMode) {
                "GREEN_ONLY" -> eval.verdict == DecisionVerdict.ACCEPT
                "GOOD_ONLY" -> eval.verdict != DecisionVerdict.DECLINE
                else -> true
            }
            val overlayOk = Settings.canDrawOverlays(appCtx)
            val bannerShown = shouldShowBanner && overlayOk
            val filterModeLabel = when (config.alertFilterMode) {
                "GREEN_ONLY" -> "Green only"
                "GOOD_ONLY" -> "Green + Orange"
                else -> "All offers"
            }
            val reasonPart = eval.filterReason?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
            val filterNote = when {
                bannerShown -> "Banner shown ($filterModeLabel$reasonPart)"
                !overlayOk -> "Hidden — Display Over Apps permission OFF"
                else -> "Filtered out ($filterModeLabel$reasonPart)"
            }
            val savedEntry = RideHistoryStore(appCtx).recordOffer(
                eval = eval,
                dropLocation = offer.dropLocation ?: settings.targetDestination,
                currencySymbol = settings.currencySymbol,
                accepted = false,
                pickupLocation = offer.pickupLocation ?: "",
                mapsDestination = config.targetDestination,
                bannerShown = bannerShown,
                filterNote = filterNote
            )

            if (shouldShowBanner && config.soundChimesEnabled) {
                OfferSoundPlayer.playForVerdict(appCtx, eval.verdict)
            }

            if (bannerShown) {
                mainHandler.post {
                    OfferOverlayService.show(
                        context = appCtx,
                        eval = eval,
                        speak = false,
                        entryId = savedEntry.id,
                        currencySymbol = settings.currencySymbol
                    )
                }
            }

            // Stage 2 (Green-only): Fast TomTom live traffic check from Google Maps destination -> next ride pickup
            val activeTomTomKey = config.tomtomApiKey.ifBlank { parserConfig.tomtomApiKey }
            var finalEval = eval
            var tomtomCalled = false
            var tomtomLeg: TrafficLegSummary? = null
            if (eval.verdict == DecisionVerdict.ACCEPT &&
                activeTomTomKey.isNotBlank() &&
                pickupPoint != null &&
                targetPoint != null
            ) {
                tomtomCalled = true
                val leg = TomTomTrafficClient.fetchLiveLeg(activeTomTomKey, targetPoint, pickupPoint)
                tomtomLeg = leg
                if (leg != null) {
                    val refined = TomTomTrafficClient.refineGreenEvaluation(
                        baseEval = eval,
                        destToPickup = leg,
                        maxPickupTrafficMin = config.maxExtraTargetMin,
                        pickupName = offer.pickupLocation ?: "pickup"
                    )
                    finalEval = refined
                    config.lastDecisionSummary = "${refined.headline}\n${refined.subtitle}"
                    val tomtomNote = "TomTom live: ${leg.travelTimeMin} min (${String.format("%.1f", leg.distanceKm)} km) · ${refined.filterReason ?: "confirmed"}"
                    RideHistoryStore(appCtx).updateEntryFilterNote(savedEntry.id, refined.verdict.name, tomtomNote)
                    val shouldShowRefined = when (config.alertFilterMode) {
                        "GREEN_ONLY" -> refined.verdict == DecisionVerdict.ACCEPT
                        "GOOD_ONLY" -> refined.verdict != DecisionVerdict.DECLINE
                        else -> true
                    }
                    if (refined.verdict != eval.verdict && config.soundChimesEnabled && shouldShowRefined) {
                        OfferSoundPlayer.playForVerdict(appCtx, refined.verdict)
                    }
                    if (overlayOk) {
                        mainHandler.post {
                            OfferOverlayService.show(
                                context = appCtx,
                                eval = refined,
                                speak = false,
                                entryId = savedEntry.id,
                                currencySymbol = settings.currencySymbol
                            )
                        }
                    }
                }
            }

            val mapsAgeSec = if (config.lastMapsUpdatedMs > 0L) {
                ((System.currentTimeMillis() - config.lastMapsUpdatedMs) / 1000L).coerceAtLeast(0L)
            } else null
            RemoteLogUploader.sendOfferDecisionEvent(
                context = appCtx,
                sourceLabel = sourceLabel,
                offer = offer,
                eval = finalEval,
                mapsDestination = config.targetDestination,
                mapsCaptureChannel = config.lastMapsCaptureChannel,
                mapsAgeSec = mapsAgeSec,
                mapsGeocoded = targetPoint != null,
                hasCurrentGps = currentPoint != null,
                pickupGeocoded = pickupPoint != null,
                overlayPermissionOk = overlayOk,
                bannerShown = bannerShown,
                tomtomCalled = tomtomCalled,
                tomtomLeg = tomtomLeg,
                evalLatencyMs = (System.currentTimeMillis() - evalStartMs).coerceAtLeast(0L)
            )
        }
    }
}
