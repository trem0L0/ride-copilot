package com.ridecopilot

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import java.util.concurrent.Executors

object OfferDispatcher {

    private val executor by lazy { Executors.newSingleThreadExecutor() }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private const val NO_TRIGGER_SAMPLE_INTERVAL_MS = 120_000L

    @Volatile
    private var lastOfferSignature: String? = null

    @Volatile
    private var lastOfferTimeMs: Long = 0L

    @Volatile
    private var lastNoTriggerSampleHash: Int = 0

    @Volatile
    private var lastNoTriggerSampleMs: Long = 0L

    fun processLines(
        context: Context,
        sourceLabel: String,
        packageName: String,
        lines: List<String>
    ) {
        val appCtx = context.applicationContext
        val config = ConfigStore(appCtx)
        if (!config.copilotEnabled || config.isPausedNow()) return

        val cleaned = lines.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) return

        val parserConfig = RemoteConfigManager.getActiveConfig(appCtx)
        if (!BillingManager.hasActiveAccess(config, parserConfig.billing)) return
        val diagnosis = RideOfferParser.parseWithDiagnosis(packageName, cleaned, parserConfig)
        val offer = diagnosis.offer

        if (offer == null) {
            val failNote = diagnosis.failReason ?: "unknown"
            if (cleaned.size >= 2 && config.isRawCaptureActive(parserConfig)) {
                val shouldLog = if (failNote != "no_trigger_word") {
                    true
                } else {
                    // Remote-controlled beta discovery: sample unknown screens at most once every 2 min
                    val nowMs = System.currentTimeMillis()
                    val skel = RideOfferParser.normalizeForUnparsedSignature(packageName, cleaned)
                    val due = (nowMs - lastNoTriggerSampleMs) >= NO_TRIGGER_SAMPLE_INTERVAL_MS && skel != lastNoTriggerSampleHash
                    if (due) {
                        lastNoTriggerSampleHash = skel
                        lastNoTriggerSampleMs = nowMs
                    }
                    due
                }
                if (shouldLog) {
                    config.appendDebugCapture("$sourceLabel (unparsed:$failNote)", packageName, cleaned)
                    RemoteLogUploader.uploadCapture(
                        context = appCtx,
                        source = "$sourceLabel (unparsed)",
                        packageName = packageName,
                        lines = cleaned,
                        parsedOffer = null,
                        configVersion = parserConfig.configVersion,
                        diagnosis = diagnosis
                    )
                }
            }
            return
        }

        if (!matchesWorkMode(config.workMode, offer.category)) {
            config.appendDebugCapture("$sourceLabel (skipped:${config.workMode}/${offer.category.name})", packageName, cleaned)
            return
        }

        val dedupeWindowMs = parserConfig.telemetry.offerDedupeSec * 1000L
        val signature = "${offer.platform}|${offer.fareAmount}|${offer.pickupKm}|${offer.tripKm}|${offer.pickupLocation}|${offer.dropLocation}"
        val now = System.currentTimeMillis()
        if (signature == lastOfferSignature && (now - lastOfferTimeMs) < dedupeWindowMs) {
            return
        }
        lastOfferSignature = signature
        lastOfferTimeMs = now

        offer.dropLocation?.takeIf { it.isNotBlank() }?.let { drop ->
            MapsDestinationTracker.rememberRecentOfferDrop(offer.platform, drop)
        }

        config.appendDebugCapture("$sourceLabel (OK)", packageName, cleaned)
        RemoteLogUploader.uploadCapture(
            context = appCtx,
            source = "$sourceLabel (OK)",
            packageName = packageName,
            lines = cleaned,
            parsedOffer = offer,
            configVersion = parserConfig.configVersion,
            diagnosis = diagnosis
        )

        executor.execute {
            try {
                val evalStartMs = System.currentTimeMillis()
                val currentPoint = GeoHelper.getLastKnownLocation(appCtx)
                val targetPoint = when {
                    config.targetLat != null && config.targetLng != null ->
                        LatLngPoint(config.targetLat!!, config.targetLng!!)
                    config.targetDestination.isNotBlank() ->
                        GeoHelper.geocodeAddress(appCtx, config.targetDestination, biasNear = currentPoint)
                    else -> null
                }

                val pickupPoint = offer.pickupLocation?.let {
                    GeoHelper.geocodeAddress(appCtx, it, biasNear = targetPoint ?: currentPoint)
                }

                val tuning = parserConfig.tuning
                val settings = CopilotSettingsFactory.build(
                    config = config,
                    parserConfig = parserConfig,
                    targetPoint = targetPoint,
                    currencyOverride = offer.currencySymbol ?: config.currencySymbol,
                    isDelivery = offer.category.isDelivery
                )

                val eval = RouteAndProfitCalculator.evaluate(offer, settings, currentPoint, pickupPoint)
                val stage1Verdict = eval.verdict
                config.lastDecisionSummary = "${eval.headline}\n${eval.subtitle}"

                val shouldShowStage1 = matchesAlertFilter(config.alertFilterMode, eval.verdict)
                val overlayOk = Settings.canDrawOverlays(appCtx)
                var finalBannerShown = shouldShowStage1 && overlayOk
                var soundPlayed = false
                val filterModeLabel = when (config.alertFilterMode) {
                    "GREEN_ONLY" -> "Accept only"
                    "GOOD_ONLY" -> "Accept + Maybe"
                    else -> "All offers"
                }
                val reasonPart = eval.filterReason?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                val filterNote = when {
                    finalBannerShown -> "Banner shown ($filterModeLabel$reasonPart)"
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
                    bannerShown = finalBannerShown,
                    filterNote = filterNote
                )

                if (shouldShowStage1 && config.soundChimesEnabled) {
                    OfferSoundPlayer.playForVerdict(appCtx, eval.verdict)
                    soundPlayed = true
                }

                if (finalBannerShown) {
                    val speakVoice = config.voiceAlertsEnabled
                    mainHandler.post {
                        OfferOverlayService.show(
                            context = appCtx,
                            eval = eval,
                            speak = speakVoice,
                            entryId = savedEntry.id,
                            currencySymbol = settings.currencySymbol
                        )
                    }
                }

                // Stage 2 (Green-only): Fast TomTom live traffic check from Google Maps destination -> next ride pickup
                val activeTomTomKey = if (parserConfig.tomtomEnabled) {
                    config.tomtomApiKey.ifBlank { parserConfig.tomtomApiKey }
                } else {
                    config.tomtomApiKey // Still allow explicit developer override if entered locally
                }
                val travelMode = TomTomTrafficClient.travelModeForVehicle(config.vehicleCategory)
                var finalEval = eval
                var tomtomCalled = false
                var tomtomLeg: TrafficLegSummary? = null
                val hasBackendTraffic = parserConfig.tomtomEnabled && BuildConfig.DEFAULT_API_BASE_URL.startsWith("https://")
                if (eval.verdict == DecisionVerdict.ACCEPT &&
                    (activeTomTomKey.isNotBlank() || hasBackendTraffic) &&
                    pickupPoint != null &&
                    targetPoint != null
                ) {
                    tomtomCalled = true
                    val leg = if (activeTomTomKey.isNotBlank()) {
                        TomTomTrafficClient.fetchLiveLeg(
                            apiKey = activeTomTomKey,
                            from = targetPoint,
                            to = pickupPoint,
                            travelMode = travelMode
                        )
                    } else {
                        TomTomTrafficClient.fetchLiveLegViaBackend(
                            apiBaseUrl = BuildConfig.DEFAULT_API_BASE_URL,
                            from = targetPoint,
                            to = pickupPoint,
                            travelMode = travelMode
                        )
                    }
                    tomtomLeg = leg
                    if (leg != null) {
                        val refined = TomTomTrafficClient.refineGreenEvaluation(
                            baseEval = eval,
                            destToPickup = leg,
                            maxPickupTrafficMin = config.maxExtraTargetMin,
                            pickupName = offer.pickupLocation ?: "pickup",
                            declineMultiplier = tuning.tomtomDeclineMultiplier,
                            appLanguage = config.appLanguage
                        )
                        finalEval = refined
                        config.lastDecisionSummary = "${refined.headline}\n${refined.subtitle}"
                        val shouldShowRefined = matchesAlertFilter(config.alertFilterMode, refined.verdict)
                        finalBannerShown = shouldShowRefined && overlayOk
                        val tomtomNote = "TomTom ($travelMode): ${leg.travelTimeMin} min (${String.format("%.1f", leg.distanceKm)} km) · ${refined.filterReason ?: "confirmed"}"
                        RideHistoryStore(appCtx).updateEntryFilterNote(
                            id = savedEntry.id,
                            verdict = refined.verdict.name,
                            filterNote = tomtomNote,
                            bannerShown = finalBannerShown
                        )
                        if (refined.verdict != eval.verdict && config.soundChimesEnabled && shouldShowRefined) {
                            OfferSoundPlayer.playForVerdict(appCtx, refined.verdict)
                            soundPlayed = true
                        }
                        if (overlayOk) {
                            val speakRefined = config.voiceAlertsEnabled && refined.verdict != eval.verdict
                            mainHandler.post {
                                if (shouldShowRefined) {
                                    OfferOverlayService.show(
                                        context = appCtx,
                                        eval = refined,
                                        speak = speakRefined,
                                        entryId = savedEntry.id,
                                        currencySymbol = settings.currencySymbol
                                    )
                                } else {
                                    OfferOverlayService.dismiss(appCtx, reason = "tomtom_filtered")
                                }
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
                    entryId = savedEntry.id,
                    offer = offer,
                    stage1Verdict = stage1Verdict,
                    eval = finalEval,
                    mapsDestination = config.targetDestination,
                    mapsCaptureChannel = config.lastMapsCaptureChannel,
                    mapsAgeSec = mapsAgeSec,
                    targetPoint = targetPoint,
                    currentPoint = currentPoint,
                    pickupPoint = pickupPoint,
                    overlayPermissionOk = overlayOk,
                    bannerShown = finalBannerShown,
                    soundPlayed = soundPlayed,
                    tomtomCalled = tomtomCalled,
                    tomtomLeg = tomtomLeg,
                    evalLatencyMs = (System.currentTimeMillis() - evalStartMs).coerceAtLeast(0L)
                )
            } catch (e: Exception) {
                RemoteLogUploader.sendErrorEvent(
                    context = appCtx,
                    component = "OfferDispatcher",
                    throwable = e,
                    details = mapOf("package_name" to packageName, "source" to sourceLabel)
                )
            }
        }
    }

    fun matchesAlertFilter(mode: String, verdict: DecisionVerdict): Boolean = when (mode) {
        "GREEN_ONLY" -> verdict == DecisionVerdict.ACCEPT
        "GOOD_ONLY" -> verdict != DecisionVerdict.DECLINE
        else -> true
    }

    fun matchesWorkMode(workMode: String, category: OfferCategory): Boolean = when (workMode.uppercase()) {
        ConfigStore.WORK_MODE_DELIVERY -> category.isDelivery
        ConfigStore.WORK_MODE_RIDE -> !category.isDelivery
        else -> true
    }
}
