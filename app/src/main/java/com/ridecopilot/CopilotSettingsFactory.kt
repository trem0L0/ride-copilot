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
        targetDestinationOverride: String? = null
    ): CopilotSettings {
        val tuning = parserConfig.tuning
        return CopilotSettings(
            currencySymbol = currencyOverride ?: config.currencySymbol,
            fuelCostPerKm = config.fuelCostPerKm,
            commissionPercent = config.commissionPercent,
            minNetPerKm = config.minNetPerKm,
            maxDetourKm = config.maxDetourKm,
            targetDestination = targetDestinationOverride ?: config.targetDestination,
            targetPoint = targetPoint,
            minNetPerHour = config.minNetPerHour,
            maxPickupKm = config.maxPickupKm,
            maxTripKm = config.maxTripKm,
            maxDurationMin = config.maxDurationMin,
            maybePayRatio = tuning.maybePayRatio,
            maybeHourlyRatio = tuning.maybeHourlyRatio,
            maybeDetourMultiplier = tuning.maybeDetourMultiplier,
            appLanguage = config.appLanguage
        )
    }
}
