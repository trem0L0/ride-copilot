package com.ridecopilot

import android.content.Context
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class ConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var copilotEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var voiceAlertsEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_ENABLED, value).apply()

    var soundChimesEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND_CHIMES, true)
        set(value) = prefs.edit().putBoolean(KEY_SOUND_CHIMES, value).apply()

    var debugModeEnabled: Boolean
        get() = prefs.getBoolean(KEY_DEBUG_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_DEBUG_ENABLED, value).apply()

    var testerAlias: String
        get() = prefs.getString(KEY_TESTER_ALIAS, "rapido_test_1") ?: "rapido_test_1"
        set(value) = prefs.edit().putString(KEY_TESTER_ALIAS, value.trim()).apply()

    var logWebhookUrl: String
        get() = prefs.getString(KEY_LOG_WEBHOOK, BuildConfig.DEFAULT_LOG_WEBHOOK)
            ?: BuildConfig.DEFAULT_LOG_WEBHOOK
        set(value) = prefs.edit().putString(KEY_LOG_WEBHOOK, value.trim()).apply()

    var remoteConfigUrl: String
        get() = prefs.getString(KEY_REMOTE_CONFIG_URL, BuildConfig.DEFAULT_REMOTE_CONFIG_URL)
            ?: BuildConfig.DEFAULT_REMOTE_CONFIG_URL
        set(value) = prefs.edit().putString(KEY_REMOTE_CONFIG_URL, value.trim()).apply()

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
        get() = prefs.getString(KEY_CURRENCY, "₹") ?: "₹"
        set(value) = prefs.edit().putString(KEY_CURRENCY, value.trim().ifEmpty { "₹" }).apply()

    var fuelCostPerKm: Double
        get() = prefs.getFloat(KEY_FUEL_PER_KM, 3.5f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_FUEL_PER_KM, value.toFloat().coerceAtLeast(0f)).apply()

    var commissionPercent: Double
        get() = prefs.getFloat(KEY_COMMISSION_PCT, 20f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_COMMISSION_PCT, value.toFloat().coerceIn(0f, 60f)).apply()

    var minNetPerKm: Double
        get() = prefs.getFloat(KEY_MIN_NET_PER_KM, 14.0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_MIN_NET_PER_KM, value.toFloat().coerceAtLeast(1f)).apply()

    var maxDetourKm: Double
        get() = prefs.getFloat(KEY_MAX_DETOUR_KM, 1.0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_MAX_DETOUR_KM, value.toFloat().coerceAtLeast(0.2f)).apply()

    var minNetPerHour: Double
        get() = prefs.getFloat(KEY_MIN_NET_PER_HOUR, 180.0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_MIN_NET_PER_HOUR, value.toFloat().coerceAtLeast(0f)).apply()

    var maxPickupKm: Double
        get() = prefs.getFloat(KEY_MAX_PICKUP_KM, 3.5f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_MAX_PICKUP_KM, value.toFloat().coerceAtLeast(0.5f)).apply()

    var maxTripKm: Double
        get() = prefs.getFloat(KEY_MAX_TRIP_KM, 25.0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_MAX_TRIP_KM, value.toFloat().coerceAtLeast(1.0f)).apply()

    var maxDurationMin: Int
        get() = prefs.getInt(KEY_MAX_DURATION_MIN, 45).coerceAtLeast(5)
        set(value) = prefs.edit().putInt(KEY_MAX_DURATION_MIN, value.coerceAtLeast(1)).apply()

    var alertFilterMode: String
        get() = prefs.getString(KEY_ALERT_FILTER_MODE, "ALL") ?: "ALL"
        set(value) = prefs.edit().putString(KEY_ALERT_FILTER_MODE, value).apply()

    var tomtomApiKey: String
        get() = prefs.getString(KEY_TOMTOM_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TOMTOM_API_KEY, value.trim()).apply()

    var maxExtraTargetMin: Int
        get() = prefs.getInt(KEY_MAX_EXTRA_TARGET_MIN, 5).coerceAtLeast(1)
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
            val fresh = java.util.UUID.randomUUID().toString()
            prefs.edit().putString(KEY_INSTALL_ID, fresh).apply()
            return fresh
        }

    var dismissedAnnouncementId: String
        get() = prefs.getString(KEY_DISMISSED_ANNOUNCEMENT_ID, "") ?: ""
        set(value) = prefs.edit().putString(KEY_DISMISSED_ANNOUNCEMENT_ID, value.trim()).apply()

    var lastNotifiedAnnouncementSig: String
        get() = prefs.getString(KEY_LAST_NOTIFIED_ANN_SIG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_NOTIFIED_ANN_SIG, value).apply()

    var appLanguage: String
        get() = prefs.getString(KEY_APP_LANGUAGE, "en") ?: "en"
        set(value) = prefs.edit().putString(KEY_APP_LANGUAGE, value).apply()

    var lastDecisionSummary: String
        get() = prefs.getString(KEY_LAST_DECISION, "No ride offers analyzed yet.") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_DECISION, value).apply()

    var debugLogs: String
        get() = prefs.getString(KEY_DEBUG_LOGS, "No raw text captured yet.") ?: ""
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

    fun appendDebugCapture(source: String, packageName: String, lines: List<String>) {
        if (!debugModeEnabled || lines.isEmpty()) return
        val time = LocalTime.now().format(TIME_FMT)
        val compact = lines.distinct().take(15).joinToString(" | ")
        val entry = "[$time] [$source] $packageName\n$compact"
        val existing = prefs.getString(KEY_DEBUG_LOGS, "") ?: ""
        val entries = buildList {
            add(entry)
            if (existing.isNotBlank() && existing != "No raw text captured yet.") {
                addAll(existing.split("\n---\n").take(MAX_DEBUG_ENTRIES - 1))
            }
        }
        prefs.edit().putString(KEY_DEBUG_LOGS, entries.joinToString("\n---\n")).apply()
    }

    fun clearDebugLogs() {
        prefs.edit().putString(KEY_DEBUG_LOGS, "No raw text captured yet.").apply()
    }

    companion object {
        private const val PREFS_NAME = "ride_copilot_prefs"
        private const val KEY_ENABLED = "copilot_enabled"
        private const val KEY_VOICE_ENABLED = "voice_enabled"
        private const val KEY_SOUND_CHIMES = "sound_chimes_enabled"
        private const val KEY_DEBUG_ENABLED = "debug_enabled"
        private const val KEY_TESTER_ALIAS = "tester_alias"
        private const val KEY_LOG_WEBHOOK = "log_webhook"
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
        private const val KEY_TOMTOM_API_KEY = "tomtom_api_key"
        private const val KEY_MAX_EXTRA_TARGET_MIN = "max_extra_target_min"
        private const val KEY_CURRENT_ETA_MIN = "current_eta_min"
        private const val KEY_LAST_MAPS_UPDATED_MS = "last_maps_updated_ms"
        private const val KEY_LAST_MAPS_CHANNEL = "last_maps_channel"
        private const val KEY_LAST_MAPS_GEOCODE_STATUS = "last_maps_geocode_status"
        private const val KEY_INSTALL_ID = "install_id"
        private const val KEY_DISMISSED_ANNOUNCEMENT_ID = "dismissed_announcement_id"
        private const val KEY_LAST_NOTIFIED_ANN_SIG = "last_notified_ann_sig"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_LAST_DECISION = "last_decision"
        private const val KEY_DEBUG_LOGS = "debug_logs"
        private const val KEY_FIRST_LAUNCH_MS = "first_launch_ms"
        private const val KEY_PRO_EXPIRES_MS = "pro_expires_ms"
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
        private const val MAX_DEBUG_ENTRIES = 30
        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss")
    }
}
