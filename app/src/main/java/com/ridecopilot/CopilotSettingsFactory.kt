package com.ridecopilot

/**
 * Single source of truth for building [CopilotSettings] from the driver's saved settings
 * + the remote tuning config. Every evaluation path (live offers, dashboard simulations,
 * onboarding demo, live profit preview) goes through here so a settings change is reflected
 * identically everywhere.
 */
object CopilotSettingsFactory {

    fun build(
        config: ConfigStore,
        parserConfig: ParserConfig,
        targetPoint: LatLngPoint?,
        currencyOverride: String? = null,
        targetDestinationOverride: String? = null,
        isDelivery: Boolean = false
    ): CopilotSettings {
        val tuning = parserConfig.tuning
        return CopilotSettings(
            currencySymbol = currencyOverride ?: config.currencySymbol,
            fuelCostPerKm = config.fuelCostPerKm,
            commissionPercent = if (isDelivery) config.deliveryCommissionPercent else config.commissionPercent,
            minNetPerKm = if (isDelivery) config.deliveryMinNetPerKm else config.minNetPerKm,
            maxDetourKm = config.maxDetourKm,
            targetDestination = targetDestinationOverride ?: config.targetDestination,
            targetPoint = targetPoint,
            minNetPerHour = if (isDelivery) config.deliveryMinNetPerHour else config.minNetPerHour,
            maxPickupKm = if (isDelivery) config.deliveryMaxPickupKm else config.maxPickupKm,
            maxTripKm = if (isDelivery) config.deliveryMaxTripKm else config.maxTripKm,
            maxDurationMin = config.maxDurationMin,
            maybePayRatio = tuning.maybePayRatio,
            maybeHourlyRatio = tuning.maybeHourlyRatio,
            maybeDetourMultiplier = tuning.maybeDetourMultiplier,
            appLanguage = config.appLanguage,
            avgWaitMin = if (isDelivery) config.deliveryAvgWaitMin else 0,
            goToKeywords = config.parseKeywordList(config.goToKeywords),
            goToAnyAfterKm = config.goToAnyAfterKm,
            blockedPickupWords = config.parseKeywordList(config.blockedPickupWords),
            blockedDropWords = config.parseKeywordList(config.blockedDropWords),
            minFareAmount = config.minFareAmount,
            maxFareAmount = config.maxFareAmount,
            acceptBoostOffers = config.acceptBoostOffers,
            paymentFilterMode = config.paymentFilterMode
        )
    }
}
