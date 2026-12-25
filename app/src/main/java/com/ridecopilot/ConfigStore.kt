package com.ridecopilot

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

class ConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun registerChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    /** Parsed remote config from the local cache, memoized so getters never re-parse JSON on hot paths. */
    fun cachedRemoteParserConfig(): ParserConfig? {
        val raw = prefs.getString(KEY_CACHED_REMOTE_JSON, "") ?: ""
        if (raw.isBlank()) return null
        synchronized(MEMO_LOCK) {
            if (raw == memoRaw) return memoParsed
            val parsed = ParserConfig.fromJson(raw)
            memoRaw = raw
            memoParsed = parsed
            return parsed
        }
    }

    private fun cachedRemoteDefaults(): RemoteDefaultSettings? =
        cachedRemoteParserConfig()?.tuning?.remoteDefaults

    var copilotEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    /** "AUTO" (smart mixte), "DELIVERY" (food/parcel only), or "RIDE" (bike-taxi/cab/auto only). */
    var workMode: String
        get() = prefs.getString(KEY_WORK_MODE, WORK_MODE_AUTO)?.uppercase()?.takeIf {
            it in setOf(WORK_MODE_AUTO, WORK_MODE_DELIVERY, WORK_MODE_RIDE)
        } ?: WORK_MODE_AUTO
        set(value) {
            val norm = value.uppercase().takeIf {
                it in setOf(WORK_MODE_AUTO, WORK_MODE_DELIVERY, WORK_MODE_RIDE)
            } ?: WORK_MODE_AUTO
            prefs.edit().putString(KEY_WORK_MODE, norm).apply()
        }

    var deliveryCommissionPercent: Double
        get() = if (prefs.contains(KEY_DELIVERY_COMMISSION_PCT)) {
            prefs.getFloat(KEY_DELIVERY_COMMISSION_PCT, 0f).toDouble()
        } else {
            cachedRemoteDefaults()?.deliveryCommissionPercent ?: 0.0
        }
        set(value) = prefs.edit().putFloat(KEY_DELIVERY_COMMISSION_PCT, value.toFloat().coerceIn(0f, 60f)).apply()

    var deliveryMinNetPerKm: Double
        get() = if (prefs.contains(KEY_DELIVERY_MIN_NET_PER_KM)) {
            prefs.getFloat(KEY_DELIVERY_MIN_NET_PER_KM, 10.0f).toDouble()
        } else {
            cachedRemoteDefaults()?.deliveryMinNetPerKm ?: 10.0
        }
        set(value) = prefs.edit().putFloat(KEY_DELIVERY_MIN_NET_PER_KM, value.toFloat().coerceAtLeast(0.5f)).apply()

    var deliveryMinNetPerHour: Double
        get() = if (prefs.contains(KEY_DELIVERY_MIN_NET_PER_HOUR)) {
            prefs.getFloat(KEY_DELIVERY_MIN_NET_PER_HOUR, 140.0f).toDouble()
        } else {
            cachedRemoteDefaults()?.deliveryMinNetPerHour ?: 140.0
        }
        set(value) = prefs.edit().putFloat(KEY_DELIVERY_MIN_NET_PER_HOUR, value.toFloat().coerceAtLeast(0f)).apply()

    var deliveryMaxPickupKm: Double
        get() = if (prefs.contains(KEY_DELIVERY_MAX_PICKUP_KM)) {
            prefs.getFloat(KEY_DELIVERY_MAX_PICKUP_KM, 3.5f).toDouble()
        } else {
            cachedRemoteDefaults()?.deliveryMaxPickupKm ?: 3.5
        }
        set(value) = prefs.edit().putFloat(KEY_DELIVERY_MAX_PICKUP_KM, value.toFloat().coerceAtLeast(0.3f)).apply()

    var deliveryMaxTripKm: Double
        get() = if (prefs.contains(KEY_DELIVERY_MAX_TRIP_KM)) {
            prefs.getFloat(KEY_DELIVERY_MAX_TRIP_KM, 12.0f).toDouble()
        } else {
            cachedRemoteDefaults()?.deliveryMaxTripKm ?: 12.0
        }
        set(value) = prefs.edit().putFloat(KEY_DELIVERY_MAX_TRIP_KM, value.toFloat().coerceAtLeast(1.0f)).apply()

    var deliveryAvgWaitMin: Int
        get() = if (prefs.contains(KEY_DELIVERY_AVG_WAIT_MIN)) {
            prefs.getInt(KEY_DELIVERY_AVG_WAIT_MIN, 8).coerceIn(0, 40)
        } else {
            (cachedRemoteDefaults()?.deliveryAvgWaitMin ?: 8).coerceIn(0, 40)
        }
        set(value) = prefs.edit().putInt(KEY_DELIVERY_AVG_WAIT_MIN, value.coerceIn(0, 40)).apply()

    var voiceAlertsEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_ENABLED, value).apply()

    var soundChimesEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND_CHIMES, true)
        set(value) = prefs.edit().putBoolean(KEY_SOUND_CHIMES, value).apply()

    var debugModeEnabled: Boolean
        get() = prefs.getBoolean(KEY_DEBUG_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_DEBUG_ENABLED, value).apply()

    var recentAppsLockedDone: Boolean
        get() = prefs.getBoolean(KEY_RECENT_APPS_LOCKED_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_RECENT_APPS_LOCKED_DONE, value).apply()

    var testerAlias: String
        get() {
            val saved = prefs.getString(KEY_TESTER_ALIAS, "") ?: ""
            if (saved.isNotBlank() && saved != LEGACY_HARDCODED_ALIAS) return saved
            val fromName = driverFirstName.lowercase().replace(Regex("[^a-z0-9_]"), "_").trim('_')
            return if (fromName.isNotBlank()) fromName else "driver_${installId.take(6)}"
        }
        set(value) {
            val cleaned = value.trim()
            if (cleaned.isEmpty() || cleaned == LEGACY_HARDCODED_ALIAS) {
                prefs.edit().remove(KEY_TESTER_ALIAS).apply()
            } else {
                prefs.edit().putString(KEY_TESTER_ALIAS, cleaned).apply()
            }
        }

    var customLogWebhookUrl: String
        get() = prefs.getString(KEY_CUSTOM_LOG_WEBHOOK, "") ?: ""
        set(value) {
            val trimmed = value.trim()
            if (trimmed.isEmpty() || trimmed == BuildConfig.DEFAULT_LOG_WEBHOOK) {
                prefs.edit().remove(KEY_CUSTOM_LOG_WEBHOOK).remove(KEY_LOG_WEBHOOK).apply()
            } else {
                prefs.edit().putString(KEY_CUSTOM_LOG_WEBHOOK, trimmed).apply()
            }
        }

    var logWebhookUrl: String
        get() = resolveEffectiveWebhookUrl(null)
        set(value) {
            customLogWebhookUrl = value
        }

    fun resolveEffectiveWebhookUrl(remoteConfig: ParserConfig?): String {
        val explicitCustom = customLogWebhookUrl
        if (explicitCustom.isNotBlank()) return explicitCustom

        // Migrate legacy saved webhook only if user actually changed it away from default
        val legacySaved = prefs.getString(KEY_LOG_WEBHOOK, "")?.trim().orEmpty()
        if (legacySaved.isNotBlank() && legacySaved != BuildConfig.DEFAULT_LOG_WEBHOOK) {
            return legacySaved
        }

        val remoteUrl = remoteConfig?.telemetry?.logWebhookUrl
            ?: cachedRemoteParserConfig()?.telemetry?.logWebhookUrl
        if (!remoteUrl.isNullOrBlank()) return remoteUrl.trim()

        return BuildConfig.DEFAULT_LOG_WEBHOOK
    }

    fun isTelemetryActive(remoteConfig: ParserConfig?): Boolean {
        val cfg = remoteConfig ?: cachedRemoteParserConfig()
        if (cfg != null && !cfg.telemetry.enabled) return false
        return true
    }

    fun isRawCaptureActive(remoteConfig: ParserConfig?): Boolean {
        val cfg = remoteConfig ?: cachedRemoteParserConfig()
        if (cfg != null && !cfg.telemetry.enabled) return false
        if (cfg?.telemetry?.forceDebugLogs == true) return true
        return cfg?.telemetry?.captureRawUnparsed == true
    }

    var remoteConfigUrl: String
        get() {
            val saved = prefs.getString(KEY_REMOTE_CONFIG_URL, "")?.trim().orEmpty()
            return saved.ifBlank { BuildConfig.DEFAULT_REMOTE_CONFIG_URL }
        }
        set(value) {
            val trimmed = value.trim()
            if (trimmed.isEmpty() || trimmed == BuildConfig.DEFAULT_REMOTE_CONFIG_URL) {
                prefs.edit().remove(KEY_REMOTE_CONFIG_URL).apply()
            } else {
                prefs.edit().putString(KEY_REMOTE_CONFIG_URL, trimmed).apply()
            }
        }

    var cachedRemoteConfigJson: String
        get() = prefs.getString(KEY_CACHED_REMOTE_JSON, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CACHED_REMOTE_JSON, value).apply()

    var activeConfigVersion: String
        get() = prefs.getString(KEY_ACTIVE_CONFIG_VERSION, ParserConfig.DEFAULT.configVersion)
            ?: ParserConfig.DEFAULT.configVersion
        set(value) = prefs.edit().putString(KEY_ACTIVE_CONFIG_VERSION, value).apply()

    var targetDestination: String
        get() = prefs.getString(KEY_TARGET_DEST, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TARGET_DEST, value.trim()).apply()

    var targetLat: Double?
        get() = if (prefs.contains(KEY_TARGET_LAT)) prefs.getFloat(KEY_TARGET_LAT, 0f).toDouble() else null
        set(value) {
            if (value == null) prefs.edit().remove(KEY_TARGET_LAT).apply()
            else prefs.edit().putFloat(KEY_TARGET_LAT, value.toFloat()).apply()
        }

    var targetLng: Double?
        get() = if (prefs.contains(KEY_TARGET_LNG)) prefs.getFloat(KEY_TARGET_LNG, 0f).toDouble() else null
        set(value) {
            if (value == null) prefs.edit().remove(KEY_TARGET_LNG).apply()
            else prefs.edit().putFloat(KEY_TARGET_LNG, value.toFloat()).apply()
        }

    var currentEta: String
        get() = prefs.getString(KEY_CURRENT_ETA, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CURRENT_ETA, value.trim()).apply()

    var currencySymbol: String
        get() {
            val saved = prefs.getString(KEY_CURRENCY, null)
            if (!saved.isNullOrBlank()) return saved
            return cachedRemoteDefaults()?.currencySymbol ?: "₹"
        }
        set(value) = prefs.edit().putString(KEY_CURRENCY, value.trim().ifEmpty { "₹" }).apply()

    var fuelCostPerKm: Double
        get() = if (prefs.contains(KEY_FUEL_PER_KM)) {
            prefs.getFloat(KEY_FUEL_PER_KM, 3.5f).toDouble()
        } else {
            cachedRemoteDefaults()?.fuelCostPerKm ?: 3.5
        }
        set(value) = prefs.edit().putFloat(KEY_FUEL_PER_KM, value.toFloat().coerceAtLeast(0f)).apply()

    var vehicleMileage: Double
        get() = if (prefs.contains(KEY_VEHICLE_MILEAGE)) prefs.getFloat(KEY_VEHICLE_MILEAGE, 0f).toDouble() else 0.0
        set(value) = prefs.edit().putFloat(KEY_VEHICLE_MILEAGE, value.toFloat().coerceAtLeast(0f)).apply()

    var fuelUnitPrice: Double
        get() = if (prefs.contains(KEY_FUEL_UNIT_PRICE)) prefs.getFloat(KEY_FUEL_UNIT_PRICE, 0f).toDouble() else 0.0
        set(value) = prefs.edit().putFloat(KEY_FUEL_UNIT_PRICE, value.toFloat().coerceAtLeast(0f)).apply()

    var vehicleOwnership: String
        get() = prefs.getString(KEY_VEHICLE_OWNERSHIP, "OWNED") ?: "OWNED"
        set(value) = prefs.edit().putString(KEY_VEHICLE_OWNERSHIP, value.uppercase()).apply()

    var vehicleRentalPeriod: String
        get() = prefs.getString(KEY_VEHICLE_RENTAL_PERIOD, "WEEKLY") ?: "WEEKLY"
        set(value) = prefs.edit().putString(KEY_VEHICLE_RENTAL_PERIOD, value.uppercase()).apply()

    var vehicleRentalCost: Double
        get() = if (prefs.contains(KEY_VEHICLE_RENTAL_COST)) prefs.getFloat(KEY_VEHICLE_RENTAL_COST, 0f).toDouble() else 0.0
        set(value) = prefs.edit().putFloat(KEY_VEHICLE_RENTAL_COST, value.toFloat().coerceAtLeast(0f)).apply()

    var vehiclePurchasePrice: Double
        get() = if (prefs.contains(KEY_VEHICLE_PURCHASE_PRICE)) prefs.getFloat(KEY_VEHICLE_PURCHASE_PRICE, 0f).toDouble() else 0.0
        set(value) = prefs.edit().putFloat(KEY_VEHICLE_PURCHASE_PRICE, value.toFloat().coerceAtLeast(0f)).apply()

    var commissionPercent: Double
        get() = if (prefs.contains(KEY_COMMISSION_PCT)) {
            prefs.getFloat(KEY_COMMISSION_PCT, 20f).toDouble()
        } else {
            cachedRemoteDefaults()?.commissionPercent ?: 20.0
        }
        set(value) = prefs.edit().putFloat(KEY_COMMISSION_PCT, value.toFloat().coerceIn(0f, 60f)).apply()

    var minNetPerKm: Double
        get() = if (prefs.contains(KEY_MIN_NET_PER_KM)) {
            prefs.getFloat(KEY_MIN_NET_PER_KM, 14.0f).toDouble()
        } else {
            cachedRemoteDefaults()?.minNetPerKm ?: 14.0
        }
        set(value) = prefs.edit().putFloat(KEY_MIN_NET_PER_KM, value.toFloat().coerceAtLeast(0.5f)).apply()

    var maxDetourKm: Double
        get() = if (prefs.contains(KEY_MAX_DETOUR_KM)) {
            prefs.getFloat(KEY_MAX_DETOUR_KM, 1.0f).toDouble()
        } else {
            cachedRemoteDefaults()?.maxDetourKm ?: 1.0
        }
        set(value) = prefs.edit().putFloat(KEY_MAX_DETOUR_KM, value.toFloat().coerceAtLeast(0.2f)).apply()

    var minNetPerHour: Double
        get() = if (prefs.contains(KEY_MIN_NET_PER_HOUR)) {
            prefs.getFloat(KEY_MIN_NET_PER_HOUR, 180.0f).toDouble()
        } else {
            cachedRemoteDefaults()?.minNetPerHour ?: 180.0
        }
        set(value) = prefs.edit().putFloat(KEY_MIN_NET_PER_HOUR, value.toFloat().coerceAtLeast(0f)).apply()

    var maxPickupKm: Double
        get() = if (prefs.contains(KEY_MAX_PICKUP_KM)) {
            prefs.getFloat(KEY_MAX_PICKUP_KM, 3.5f).toDouble()
        } else {
            cachedRemoteDefaults()?.maxPickupKm ?: 3.5
        }
        set(value) = prefs.edit().putFloat(KEY_MAX_PICKUP_KM, value.toFloat().coerceAtLeast(0.3f)).apply()

    var maxTripKm: Double
        get() = if (prefs.contains(KEY_MAX_TRIP_KM)) {
            prefs.getFloat(KEY_MAX_TRIP_KM, 25.0f).toDouble()
        } else {
            cachedRemoteDefaults()?.maxTripKm ?: 25.0
        }
        set(value) = prefs.edit().putFloat(KEY_MAX_TRIP_KM, value.toFloat().coerceAtLeast(1.0f)).apply()

    var maxDurationMin: Int
        get() = if (prefs.contains(KEY_MAX_DURATION_MIN)) {
            prefs.getInt(KEY_MAX_DURATION_MIN, 45).coerceAtLeast(5)
        } else {
            (cachedRemoteDefaults()?.maxDurationMin ?: 45).coerceAtLeast(5)
        }
        set(value) = prefs.edit().putInt(KEY_MAX_DURATION_MIN, value.coerceAtLeast(5)).apply()

    var alertFilterMode: String
        get() = prefs.getString(KEY_ALERT_FILTER_MODE, "ALL") ?: "ALL"
        set(value) = prefs.edit().putString(KEY_ALERT_FILTER_MODE, value).apply()

    var overlayPositionMode: String
        get() = prefs.getString(KEY_OVERLAY_POSITION_MODE, "AUTO") ?: "AUTO"
        set(value) = prefs.edit().putString(KEY_OVERLAY_POSITION_MODE, value.uppercase()).apply()

    var overlayDurationSec: Int
        get() = if (prefs.contains(KEY_OVERLAY_DURATION_SEC)) {
            prefs.getInt(KEY_OVERLAY_DURATION_SEC, 12).coerceIn(4, 45)
        } else {
            val remoteMs = cachedRemoteParserConfig()?.tuning?.overlayDisplayDurationMs ?: 12_000L
            (remoteMs / 1000L).toInt().coerceIn(4, 45)
        }
        set(value) = prefs.edit().putInt(KEY_OVERLAY_DURATION_SEC, value.coerceIn(4, 45)).apply()

    var tomtomApiKey: String
        get() = prefs.getString(KEY_TOMTOM_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TOMTOM_API_KEY, value.trim()).apply()

    var maxExtraTargetMin: Int
        get() = if (prefs.contains(KEY_MAX_EXTRA_TARGET_MIN)) {
            prefs.getInt(KEY_MAX_EXTRA_TARGET_MIN, 5).coerceAtLeast(1)
        } else {
            (cachedRemoteDefaults()?.maxExtraTargetMin ?: 5).coerceAtLeast(1)
        }
        set(value) = prefs.edit().putInt(KEY_MAX_EXTRA_TARGET_MIN, value.coerceAtLeast(1)).apply()

    var currentEtaMinutes: Int
        get() = prefs.getInt(KEY_CURRENT_ETA_MIN, 0)
        set(value) = prefs.edit().putInt(KEY_CURRENT_ETA_MIN, value.coerceAtLeast(0)).apply()

    var lastMapsUpdatedMs: Long
        get() = prefs.getLong(KEY_LAST_MAPS_UPDATED_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_MAPS_UPDATED_MS, value).apply()

    var lastMapsCaptureChannel: String
        get() = prefs.getString(KEY_LAST_MAPS_CHANNEL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_MAPS_CHANNEL, value).apply()

    var lastMapsGeocodeStatus: String
        get() = prefs.getString(KEY_LAST_MAPS_GEOCODE_STATUS, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_MAPS_GEOCODE_STATUS, value).apply()

    val installId: String
        get() {
            val saved = prefs.getString(KEY_INSTALL_ID, "") ?: ""
            if (saved.isNotBlank()) return saved
            val fresh = UUID.randomUUID().toString()
            prefs.edit().putString(KEY_INSTALL_ID, fresh).apply()
            return fresh
        }

    var dismissedAnnouncementId: String
        get() = prefs.getString(KEY_DISMISSED_ANNOUNCEMENT_ID, "") ?: ""
        set(value) {
            val trimmed = value.trim()
            prefs.edit().putString(KEY_DISMISSED_ANNOUNCEMENT_ID, trimmed).apply()
            if (trimmed.isNotEmpty()) markAnnouncementDismissed(trimmed)
        }

    fun isAnnouncementDismissed(sig: String): Boolean {
        if (sig.isBlank()) return false
        if (sig == dismissedAnnouncementId) return true
        val set = prefs.getStringSet(KEY_DISMISSED_ANN_SET, emptySet()) ?: emptySet()
        return sig in set
    }

    fun markAnnouncementDismissed(sig: String) {
        if (sig.isBlank()) return
        val updated = LinkedHashSet(prefs.getStringSet(KEY_DISMISSED_ANN_SET, emptySet()) ?: emptySet())
        updated.add(sig)
        prefs.edit()
            .putString(KEY_DISMISSED_ANNOUNCEMENT_ID, sig)
            .putStringSet(KEY_DISMISSED_ANN_SET, updated)
            .apply()
    }

    fun hasModalAnnouncementShown(sig: String): Boolean {
        if (sig.isBlank()) return false
        val set = prefs.getStringSet(KEY_SHOWN_MODAL_ANN_SET, emptySet()) ?: emptySet()
        return sig in set
    }

    fun markModalAnnouncementShown(sig: String) {
        if (sig.isBlank()) return
        val updated = LinkedHashSet(prefs.getStringSet(KEY_SHOWN_MODAL_ANN_SET, emptySet()) ?: emptySet())
        updated.add(sig)
        prefs.edit().putStringSet(KEY_SHOWN_MODAL_ANN_SET, updated).apply()
    }

    fun hasBannerImpressionLogged(sig: String): Boolean {
        if (sig.isBlank()) return false
        val set = prefs.getStringSet(KEY_LOGGED_BANNER_ANN_SET, emptySet()) ?: emptySet()
        return sig in set
    }

    fun markBannerImpressionLogged(sig: String) {
        if (sig.isBlank()) return
        val updated = LinkedHashSet(prefs.getStringSet(KEY_LOGGED_BANNER_ANN_SET, emptySet()) ?: emptySet())
        updated.add(sig)
        prefs.edit().putStringSet(KEY_LOGGED_BANNER_ANN_SET, updated).apply()
    }

    var lastNotifiedAnnouncementSig: String
        get() = prefs.getString(KEY_LAST_NOTIFIED_ANN_SIG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_NOTIFIED_ANN_SIG, value).apply()

    fun isAnnouncementSystemNotified(sig: String): Boolean {
        if (sig.isBlank()) return false
        if (sig == lastNotifiedAnnouncementSig) return true
        val set = prefs.getStringSet(KEY_NOTIFIED_ANN_SET, emptySet()) ?: emptySet()
        return sig in set
    }

    fun markAnnouncementSystemNotified(sig: String) {
        if (sig.isBlank()) return
        val updated = LinkedHashSet(prefs.getStringSet(KEY_NOTIFIED_ANN_SET, emptySet()) ?: emptySet())
        updated.add(sig)
        prefs.edit()
            .putString(KEY_LAST_NOTIFIED_ANN_SIG, sig)
            .putStringSet(KEY_NOTIFIED_ANN_SET, updated)
            .apply()
    }

    var appLanguage: String
        get() = AppStrings.normalizeLang(prefs.getString(KEY_APP_LANGUAGE, "en") ?: "en")
        set(value) = prefs.edit().putString(KEY_APP_LANGUAGE, AppStrings.normalizeLang(value)).apply()

    var lastDecisionSummary: String
        get() = prefs.getString(KEY_LAST_DECISION, "No ride offers analyzed yet.") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_DECISION, value).apply()

    var debugLogs: String
        get() = prefs.getString(KEY_DEBUG_LOGS, EMPTY_DEBUG_PLACEHOLDER) ?: EMPTY_DEBUG_PLACEHOLDER
        set(value) = prefs.edit().putString(KEY_DEBUG_LOGS, value).apply()

    var firstLaunchMs: Long
        get() {
            val saved = prefs.getLong(KEY_FIRST_LAUNCH_MS, 0L)
            if (saved > 0L) return saved
            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_FIRST_LAUNCH_MS, now).apply()
            return now
        }
        set(value) = prefs.edit().putLong(KEY_FIRST_LAUNCH_MS, value).apply()

    var proExpiresAtMs: Long
        get() = prefs.getLong(KEY_PRO_EXPIRES_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_PRO_EXPIRES_MS, value).apply()

    var serverBlocked: Boolean
        get() = prefs.getBoolean(KEY_SERVER_BLOCKED, false)
        set(value) = prefs.edit().putBoolean(KEY_SERVER_BLOCKED, value).apply()

    var serverBlockMessage: String
        get() = prefs.getString(KEY_SERVER_BLOCK_MSG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SERVER_BLOCK_MSG, value).apply()

    var lastLicenseSyncMs: Long
        get() = prefs.getLong(KEY_LAST_LICENSE_SYNC_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_LICENSE_SYNC_MS, value).apply()

    var maxObservedClockMs: Long
        get() = prefs.getLong(KEY_MAX_OBSERVED_CLOCK_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_MAX_OBSERVED_CLOCK_MS, value).apply()

    fun advanceClockHighWaterMark(candidateMs: Long): Long {
        val current = maxObservedClockMs
        return if (candidateMs > current) {
            maxObservedClockMs = candidateMs
            candidateMs
        } else {
            current
        }
    }

    var appliedPromoCode: String
        get() = prefs.getString(KEY_APPLIED_PROMO, "") ?: ""
        set(value) = prefs.edit().putString(KEY_APPLIED_PROMO, value.trim().uppercase()).apply()

    var discountPercent: Int
        get() = prefs.getInt(KEY_DISCOUNT_PCT, 0).coerceIn(0, 100)
        set(value) = prefs.edit().putInt(KEY_DISCOUNT_PCT, value.coerceIn(0, 100)).apply()

    var lastPaymentUtr: String
        get() = prefs.getString(KEY_LAST_UTR, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_UTR, value.trim()).apply()

    var onboardingCompleted: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    var driverPhone: String
        get() = prefs.getString(KEY_DRIVER_PHONE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_DRIVER_PHONE, value.trim()).apply()

    var driverFirstName: String
        get() = prefs.getString(KEY_DRIVER_FIRST_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_DRIVER_FIRST_NAME, value.trim()).apply()

    var vehicleCategory: String
        get() = prefs.getString(KEY_VEHICLE_CATEGORY, VehicleCategory.BIKE_SCOOTER.name)
            ?: VehicleCategory.BIKE_SCOOTER.name
        set(value) = prefs.edit().putString(KEY_VEHICLE_CATEGORY, value).apply()

    var vehicleFuelType: String
        get() = prefs.getString(KEY_VEHICLE_FUEL, FuelType.PETROL.name)
            ?: FuelType.PETROL.name
        set(value) = prefs.edit().putString(KEY_VEHICLE_FUEL, value).apply()

    var vehicleModelId: String
        get() = prefs.getString(KEY_VEHICLE_MODEL_ID, "") ?: ""
        set(value) = prefs.edit().putString(KEY_VEHICLE_MODEL_ID, value).apply()

    var vehicleModelName: String
        get() = prefs.getString(KEY_VEHICLE_MODEL_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_VEHICLE_MODEL_NAME, value.trim()).apply()

    var lastActiveScreen: String
        get() = prefs.getString(KEY_LAST_ACTIVE_SCREEN, "AppStart") ?: "AppStart"
        set(value) = prefs.edit().putString(KEY_LAST_ACTIVE_SCREEN, value).apply()

    var totalLogsSentCount: Long
        get() = prefs.getLong(KEY_TOTAL_LOGS_SENT, 0L)
        set(value) = prefs.edit().putLong(KEY_TOTAL_LOGS_SENT, value).apply()

    var lastPromptedUpdateSig: String
        get() = prefs.getString(KEY_LAST_PROMPTED_UPDATE_SIG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_PROMPTED_UPDATE_SIG, value).apply()

    var lastNotifiedUpdateSig: String
        get() = prefs.getString(KEY_LAST_NOTIFIED_UPDATE_SIG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_NOTIFIED_UPDATE_SIG, value).apply()

    var lastLogSyncStatus: String
        get() = prefs.getString(KEY_LAST_LOG_SYNC_STATUS, "Idle") ?: "Idle"
        set(value) = prefs.edit().putString(KEY_LAST_LOG_SYNC_STATUS, value).apply()

    fun nextLogSequence(): Long {
        synchronized(SEQ_LOCK) {
            var counter = logSeqCounter
            if (counter == null) {
                counter = AtomicLong(prefs.getLong(KEY_LOG_EVENT_SEQ, 0L))
                logSeqCounter = counter
            }
            val next = counter.incrementAndGet()
            prefs.edit().putLong(KEY_LOG_EVENT_SEQ, next).apply()
            return next
        }
    }

    fun settingsSnapshotMap(): Map<String, Any> = linkedMapOf(
        "currency_symbol" to currencySymbol,
        "fuel_cost_per_km" to fuelCostPerKm,
        "commission_pct" to commissionPercent,
        "min_net_per_km" to minNetPerKm,
        "min_net_per_hour" to minNetPerHour,
        "max_detour_km" to maxDetourKm,
        "max_pickup_km" to maxPickupKm,
        "max_trip_km" to maxTripKm,
        "max_duration_min" to maxDurationMin,
        "max_extra_target_min" to maxExtraTargetMin,
        "alert_filter_mode" to alertFilterMode,
        "overlay_position_mode" to overlayPositionMode,
        "overlay_duration_sec" to overlayDurationSec,
        "sound_chimes_enabled" to soundChimesEnabled,
        "copilot_enabled" to copilotEnabled,
        "work_mode" to workMode,
        "delivery_commission_pct" to deliveryCommissionPercent,
        "delivery_min_net_per_km" to deliveryMinNetPerKm,
        "delivery_min_net_per_hour" to deliveryMinNetPerHour,
        "delivery_avg_wait_min" to deliveryAvgWaitMin,
        "app_language" to appLanguage,
        "go_to_keywords" to goToKeywords,
        "go_to_any_after_km" to goToAnyAfterKm,
        "blocked_pickup_words" to blockedPickupWords,
        "blocked_drop_words" to blockedDropWords,
        "min_fare_amount" to minFareAmount,
        "max_fare_amount" to maxFareAmount,
        "accept_boost_offers" to acceptBoostOffers,
        "payment_filter_mode" to paymentFilterMode,
        "floating_bubble_enabled" to floatingBubbleEnabled,
        "ocr_fallback_enabled" to ocrFallbackEnabled
    )

    var goToKeywords: String
        get() = prefs.getString(KEY_GO_TO_KEYWORDS, "") ?: ""
        set(value) = prefs.edit().putString(KEY_GO_TO_KEYWORDS, value.trim()).apply()

    var goToAnyAfterKm: Double
        get() = prefs.getFloat(KEY_GO_TO_ANY_AFTER_KM, 0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_GO_TO_ANY_AFTER_KM, value.toFloat().coerceAtLeast(0f)).apply()

    var blockedPickupWords: String
        get() = prefs.getString(KEY_BLOCKED_PICKUP_WORDS, "") ?: ""
        set(value) = prefs.edit().putString(KEY_BLOCKED_PICKUP_WORDS, value.trim()).apply()

    var blockedDropWords: String
        get() = prefs.getString(KEY_BLOCKED_DROP_WORDS, "") ?: ""
        set(value) = prefs.edit().putString(KEY_BLOCKED_DROP_WORDS, value.trim()).apply()

    var minFareAmount: Double
        get() = prefs.getFloat(KEY_MIN_FARE_AMOUNT, 0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_MIN_FARE_AMOUNT, value.toFloat().coerceAtLeast(0f)).apply()

    var maxFareAmount: Double
        get() = prefs.getFloat(KEY_MAX_FARE_AMOUNT, 0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_MAX_FARE_AMOUNT, value.toFloat().coerceAtLeast(0f)).apply()

    var acceptBoostOffers: Boolean
        get() = prefs.getBoolean(KEY_ACCEPT_BOOST_OFFERS, true)
        set(value) = prefs.edit().putBoolean(KEY_ACCEPT_BOOST_OFFERS, value).apply()

    /** "ALL", "CASH_ONLY", or "ONLINE_ONLY" */
    var paymentFilterMode: String
        get() = prefs.getString(KEY_PAYMENT_FILTER_MODE, PAYMENT_FILTER_ALL)?.uppercase()?.takeIf {
            it in setOf(PAYMENT_FILTER_ALL, PAYMENT_FILTER_CASH_ONLY, PAYMENT_FILTER_ONLINE_ONLY)
        } ?: PAYMENT_FILTER_ALL
        set(value) {
            val norm = value.uppercase().takeIf {
                it in setOf(PAYMENT_FILTER_ALL, PAYMENT_FILTER_CASH_ONLY, PAYMENT_FILTER_ONLINE_ONLY)
            } ?: PAYMENT_FILTER_ALL
            prefs.edit().putString(KEY_PAYMENT_FILTER_MODE, norm).apply()
        }

    var floatingBubbleEnabled: Boolean
        get() = prefs.getBoolean(KEY_FLOATING_BUBBLE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_FLOATING_BUBBLE_ENABLED, value).apply()

    var ocrFallbackEnabled: Boolean
        get() = prefs.getBoolean(KEY_OCR_FALLBACK_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_OCR_FALLBACK_ENABLED, value).apply()

    var pausedUntilMs: Long
        get() = prefs.getLong(KEY_PAUSED_UNTIL_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_PAUSED_UNTIL_MS, value.coerceAtLeast(0L)).apply()

    fun isPausedNow(): Boolean = pausedUntilMs > System.currentTimeMillis()

    fun pauseRemainingMinutes(): Int {
        val remMs = pausedUntilMs - System.currentTimeMillis()
        if (remMs <= 0L) return 0
        return ((remMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
    }

    fun pauseForMinutes(minutes: Int) {
        pausedUntilMs = System.currentTimeMillis() + minutes.coerceAtLeast(1) * 60_000L
    }

    fun resumeFromPause() {
        pausedUntilMs = 0L
    }

    fun parseKeywordList(raw: String): List<String> =
        raw.split(',', ';', '\n').map { it.trim() }.filter { it.length >= 2 }

    fun appendDebugCapture(source: String, packageName: String, lines: List<String>, force: Boolean = false) {
        if ((!isRawCaptureActive(null) && !force) || lines.isEmpty()) return
        val compact = lines.distinct().take(18).joinToString(" | ")
        val dedupeKey = "$source|$packageName|$compact"
        val now = System.currentTimeMillis()
        synchronized(DEBUG_LOG_LOCK) {
            if (!force && dedupeKey == lastDebugCaptureKey && (now - lastDebugCaptureMs) < DEBUG_CAPTURE_DEDUPE_MS) {
                return
            }
            lastDebugCaptureKey = dedupeKey
            lastDebugCaptureMs = now
            val time = LocalDateTime.now().format(TIME_FMT)
            val entry = "[$time] [$source] $packageName\n$compact"
            val existing = prefs.getString(KEY_DEBUG_LOGS, "") ?: ""
            val entries = buildList {
                add(entry)
                if (existing.isNotBlank() && existing != EMPTY_DEBUG_PLACEHOLDER) {
                    addAll(existing.split("\n---\n").take(MAX_DEBUG_ENTRIES - 1))
                }
            }
            prefs.edit().putString(KEY_DEBUG_LOGS, entries.joinToString("\n---\n")).apply()
        }
    }

    fun clearDebugLogs() {
        prefs.edit().putString(KEY_DEBUG_LOGS, EMPTY_DEBUG_PLACEHOLDER).apply()
    }

    companion object {
        private const val PREFS_NAME = "ride_copilot_prefs"
        private const val LEGACY_HARDCODED_ALIAS = "rapido_test_1"
        private const val EMPTY_DEBUG_PLACEHOLDER = "No raw text captured yet."
        private val SEQ_LOCK = Any()
        private val DEBUG_LOG_LOCK = Any()
        private val MEMO_LOCK = Any()
        @Volatile private var logSeqCounter: AtomicLong? = null
        @Volatile private var lastDebugCaptureKey: String = ""
        @Volatile private var lastDebugCaptureMs: Long = 0L
        private const val DEBUG_CAPTURE_DEDUPE_MS = 10_000L
        @Volatile private var memoRaw: String? = null
        @Volatile private var memoParsed: ParserConfig? = null

        const val WORK_MODE_AUTO = "AUTO"
        const val WORK_MODE_DELIVERY = "DELIVERY"
        const val WORK_MODE_RIDE = "RIDE"

        const val PAYMENT_FILTER_ALL = "ALL"
        const val PAYMENT_FILTER_CASH_ONLY = "CASH_ONLY"
        const val PAYMENT_FILTER_ONLINE_ONLY = "ONLINE_ONLY"

        private const val KEY_ENABLED = "copilot_enabled"
        private const val KEY_WORK_MODE = "work_mode"
        private const val KEY_DELIVERY_COMMISSION_PCT = "delivery_commission_pct"
        private const val KEY_DELIVERY_MIN_NET_PER_KM = "delivery_min_net_per_km"
        private const val KEY_DELIVERY_MIN_NET_PER_HOUR = "delivery_min_net_per_hour"
        private const val KEY_DELIVERY_MAX_PICKUP_KM = "delivery_max_pickup_km"
        private const val KEY_DELIVERY_MAX_TRIP_KM = "delivery_max_trip_km"
        private const val KEY_DELIVERY_AVG_WAIT_MIN = "delivery_avg_wait_min"
        private const val KEY_VOICE_ENABLED = "voice_enabled"
        private const val KEY_SOUND_CHIMES = "sound_chimes_enabled"
        private const val KEY_DEBUG_ENABLED = "debug_enabled"
        private const val KEY_RECENT_APPS_LOCKED_DONE = "recent_apps_locked_done"
        private const val KEY_TESTER_ALIAS = "tester_alias"
        private const val KEY_LOG_WEBHOOK = "log_webhook"
        private const val KEY_CUSTOM_LOG_WEBHOOK = "custom_log_webhook"
        private const val KEY_REMOTE_CONFIG_URL = "remote_config_url"
        private const val KEY_CACHED_REMOTE_JSON = "cached_remote_json"
        private const val KEY_ACTIVE_CONFIG_VERSION = "active_config_version"
        private const val KEY_TARGET_DEST = "target_dest"
        private const val KEY_TARGET_LAT = "target_lat"
        private const val KEY_TARGET_LNG = "target_lng"
        private const val KEY_CURRENT_ETA = "current_eta"
        private const val KEY_CURRENCY = "currency_symbol"
        private const val KEY_FUEL_PER_KM = "fuel_per_km"
        private const val KEY_COMMISSION_PCT = "commission_pct"
        private const val KEY_MIN_NET_PER_KM = "min_net_per_km"
        private const val KEY_MAX_DETOUR_KM = "max_detour_km"
        private const val KEY_MIN_NET_PER_HOUR = "min_net_per_hour"
        private const val KEY_MAX_PICKUP_KM = "max_pickup_km"
        private const val KEY_MAX_TRIP_KM = "max_trip_km"
        private const val KEY_MAX_DURATION_MIN = "max_duration_min"
        private const val KEY_ALERT_FILTER_MODE = "alert_filter_mode"
        private const val KEY_OVERLAY_POSITION_MODE = "overlay_position_mode"
        private const val KEY_OVERLAY_DURATION_SEC = "overlay_duration_sec"
        private const val KEY_TOMTOM_API_KEY = "tomtom_api_key"
        private const val KEY_MAX_EXTRA_TARGET_MIN = "max_extra_target_min"
        private const val KEY_CURRENT_ETA_MIN = "current_eta_min"
        private const val KEY_LAST_MAPS_UPDATED_MS = "last_maps_updated_ms"
        private const val KEY_LAST_MAPS_CHANNEL = "last_maps_channel"
        private const val KEY_LAST_MAPS_GEOCODE_STATUS = "last_maps_geocode_status"
        private const val KEY_INSTALL_ID = "install_id"
        private const val KEY_DISMISSED_ANNOUNCEMENT_ID = "dismissed_announcement_id"
        private const val KEY_DISMISSED_ANN_SET = "dismissed_ann_set"
        private const val KEY_SHOWN_MODAL_ANN_SET = "shown_modal_ann_set"
        private const val KEY_LOGGED_BANNER_ANN_SET = "logged_banner_ann_set"
        private const val KEY_LAST_NOTIFIED_ANN_SIG = "last_notified_ann_sig"
        private const val KEY_NOTIFIED_ANN_SET = "notified_ann_set"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_LAST_DECISION = "last_decision"
        private const val KEY_DEBUG_LOGS = "debug_logs"
        private const val KEY_FIRST_LAUNCH_MS = "first_launch_ms"
        private const val KEY_PRO_EXPIRES_MS = "pro_expires_ms"
        private const val KEY_SERVER_BLOCKED = "server_blocked"
        private const val KEY_SERVER_BLOCK_MSG = "server_block_msg"
        private const val KEY_LAST_LICENSE_SYNC_MS = "last_license_sync_ms"
        private const val KEY_MAX_OBSERVED_CLOCK_MS = "max_observed_clock_ms"
        private const val KEY_APPLIED_PROMO = "applied_promo_code"
        private const val KEY_DISCOUNT_PCT = "discount_percent"
        private const val KEY_LAST_UTR = "last_payment_utr"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_DRIVER_PHONE = "driver_phone"
        private const val KEY_DRIVER_FIRST_NAME = "driver_first_name"
        private const val KEY_VEHICLE_CATEGORY = "vehicle_category"
        private const val KEY_VEHICLE_FUEL = "vehicle_fuel"
        private const val KEY_VEHICLE_MODEL_ID = "vehicle_model_id"
        private const val KEY_VEHICLE_MODEL_NAME = "vehicle_model_name"
        private const val KEY_VEHICLE_MILEAGE = "vehicle_mileage"
        private const val KEY_FUEL_UNIT_PRICE = "fuel_unit_price"
        private const val KEY_VEHICLE_OWNERSHIP = "vehicle_ownership"
        private const val KEY_VEHICLE_RENTAL_PERIOD = "vehicle_rental_period"
        private const val KEY_VEHICLE_RENTAL_COST = "vehicle_rental_cost"
        private const val KEY_VEHICLE_PURCHASE_PRICE = "vehicle_purchase_price"
        private const val KEY_LAST_ACTIVE_SCREEN = "last_active_screen"
        private const val KEY_LOG_EVENT_SEQ = "log_event_seq"
        private const val KEY_TOTAL_LOGS_SENT = "total_logs_sent"
        private const val KEY_LAST_LOG_SYNC_STATUS = "last_log_sync_status"
        private const val KEY_LAST_PROMPTED_UPDATE_SIG = "last_prompted_update_sig"
        private const val KEY_GO_TO_KEYWORDS = "go_to_keywords"
        private const val KEY_GO_TO_ANY_AFTER_KM = "go_to_any_after_km"
        private const val KEY_BLOCKED_PICKUP_WORDS = "blocked_pickup_words"
        private const val KEY_BLOCKED_DROP_WORDS = "blocked_drop_words"
        private const val KEY_MIN_FARE_AMOUNT = "min_fare_amount"
        private const val KEY_MAX_FARE_AMOUNT = "max_fare_amount"
        private const val KEY_ACCEPT_BOOST_OFFERS = "accept_boost_offers"
        private const val KEY_PAYMENT_FILTER_MODE = "payment_filter_mode"
        private const val KEY_FLOATING_BUBBLE_ENABLED = "floating_bubble_enabled"
        private const val KEY_OCR_FALLBACK_ENABLED = "ocr_fallback_enabled"
        private const val KEY_PAUSED_UNTIL_MS = "paused_until_ms"
        private const val KEY_LAST_NOTIFIED_UPDATE_SIG = "last_notified_update_sig"
        private const val MAX_DEBUG_ENTRIES = 80
        private val TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS")
    }
}
