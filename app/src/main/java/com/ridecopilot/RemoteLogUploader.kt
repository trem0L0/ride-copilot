package com.ridecopilot

import android.content.Context
import android.os.Build
import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object RemoteLogUploader {

    private const val TAG = "RideCopilotLog"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val executor = Executors.newSingleThreadExecutor()
    private val processSessionId: String = UUID.randomUUID().toString().take(12)

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var lastUploadHash: Int = 0

    @Volatile
    private var lastUploadMs: Long = 0L

    @Volatile
    private var lastMapsLogKey: String = ""

    @Volatile
    private var lastMapsLogMs: Long = 0L

    @Volatile
    private var lastSessionLogMs: Long = 0L

    fun uploadCapture(
        context: Context,
        source: String,
        packageName: String,
        lines: List<String>,
        parsedOffer: ParsedRideOffer?,
        configVersion: String
    ) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (!store.debugModeEnabled || webhookUrl.isBlank()) return

        val hash = (packageName + lines.joinToString("|")).hashCode()
        val now = System.currentTimeMillis()
        if (hash == lastUploadHash && (now - lastUploadMs) < 12_000L) {
            return
        }
        lastUploadHash = hash
        lastUploadMs = now

        val payload = JSONObject().apply {
            putCommonFields(this, store, source = source, eventType = if (parsedOffer != null) "OfferParsed" else "RawUnparsed")
            put("config_version", configVersion)
            put("package_name", packageName)
            put("parsed_ok", parsedOffer != null)
            if (parsedOffer != null) {
                put("parsed_offer", JSONObject().apply {
                    put("platform", parsedOffer.platform)
                    put("fare", parsedOffer.fareAmount)
                    put("currency", parsedOffer.currencySymbol ?: JSONObject.NULL)
                    put("pickup_km", parsedOffer.pickupKm)
                    put("trip_km", parsedOffer.tripKm)
                    put("duration_min", parsedOffer.durationMin ?: JSONObject.NULL)
                    put("pickup_location", parsedOffer.pickupLocation ?: JSONObject.NULL)
                    put("drop_location", parsedOffer.dropLocation ?: JSONObject.NULL)
                })
            } else {
                put("parsed_offer", JSONObject.NULL)
            }
            put("lines", JSONArray(lines.take(30)))
        }

        postJson(webhookUrl, payload) { _, _ -> }
    }

    fun sendTestLog(context: Context, onDone: (Boolean, String) -> Unit) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (webhookUrl.isBlank()) {
            onDone(false, "Log webhook URL is not set")
            return
        }

        val payload = JSONObject().apply {
            putCommonFields(this, store, source = "TestPing", eventType = "TestPing")
            put("package_name", "com.rapido.captain")
            put("parsed_ok", true)
            put("lines", JSONArray(listOf("Rapido Captain", "₹145", "1.1 km away", "6.4 km", "Accept")))
        }

        postJson(webhookUrl, payload, onDone)
    }

    fun sendBillingEvent(
        context: Context,
        eventType: String,
        details: Map<String, Any>
    ) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, store, source = "Billing", eventType = eventType)
            details.forEach { (k, v) -> put(k, v) }
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    fun sendMapsNavEvent(
        context: Context,
        captureChannel: String,
        raw: RawMapsNotification?,
        rawUiLines: List<String> = emptyList(),
        parsed: ParsedMapsNavigation?,
        geocodeOk: Boolean,
        point: LatLngPoint?
    ) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (webhookUrl.isBlank()) return

        val key = "$captureChannel|${parsed?.destination ?: "NONE"}|${parsed?.eta ?: "NONE"}|$geocodeOk|${raw?.title ?: ""}"
        val now = System.currentTimeMillis()
        if (key == lastMapsLogKey && (now - lastMapsLogMs) < 25_000L) return
        lastMapsLogKey = key
        lastMapsLogMs = now

        val payload = JSONObject().apply {
            putCommonFields(
                this,
                store,
                source = "GoogleMapsNav",
                eventType = when {
                    parsed == null -> "MapsUnparsed"
                    parsed.destination.isNullOrBlank() -> "MapsEtaOnly"
                    geocodeOk -> "MapsDestinationGeocoded"
                    else -> "MapsDestinationGeocodeFailed"
                }
            )
            put("capture_channel", captureChannel)
            put("maps_parsed_ok", parsed != null)
            put("maps_destination", parsed?.destination ?: JSONObject.NULL)
            put("maps_eta", parsed?.eta ?: JSONObject.NULL)
            put("maps_eta_min", parsed?.etaMinutes ?: JSONObject.NULL)
            put("maps_geocode_ok", geocodeOk)
            put("maps_lat", point?.lat ?: JSONObject.NULL)
            put("maps_lng", point?.lng ?: JSONObject.NULL)
            put("is_ongoing", raw?.isOngoing ?: JSONObject.NULL)
            put("notif_channel_id", raw?.channelId ?: JSONObject.NULL)
            put("notif_category", raw?.category ?: JSONObject.NULL)
            put("raw_title", raw?.title ?: JSONObject.NULL)
            put("raw_text", raw?.text ?: JSONObject.NULL)
            put("raw_subtext", raw?.subText ?: JSONObject.NULL)
            put("raw_bigtext", raw?.bigText ?: JSONObject.NULL)
            put("raw_infotext", raw?.infoText ?: JSONObject.NULL)
            put("raw_summarytext", raw?.summaryText ?: JSONObject.NULL)
            if (raw != null && raw.textLines.isNotEmpty()) {
                put("raw_text_lines", JSONArray(raw.textLines.take(12)))
            }
            if (rawUiLines.isNotEmpty()) {
                put("raw_ui_lines", JSONArray(rawUiLines.take(20)))
            }
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    fun sendOfferDecisionEvent(
        context: Context,
        sourceLabel: String,
        offer: ParsedRideOffer,
        eval: OfferEvaluation,
        mapsDestination: String,
        mapsCaptureChannel: String,
        mapsAgeSec: Long?,
        mapsGeocoded: Boolean,
        hasCurrentGps: Boolean,
        pickupGeocoded: Boolean,
        overlayPermissionOk: Boolean,
        bannerShown: Boolean,
        tomtomCalled: Boolean,
        tomtomLeg: TrafficLegSummary?,
        evalLatencyMs: Long
    ) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, store, source = "OfferDecision", eventType = "OfferEvaluated")
            put("capture_source", sourceLabel)
            put("platform", offer.platform)
            put("fare", offer.fareAmount)
            put("pickup_km", offer.pickupKm)
            put("trip_km", offer.tripKm)
            put("duration_min", offer.durationMin ?: JSONObject.NULL)
            put("pickup_location", offer.pickupLocation ?: JSONObject.NULL)
            put("drop_location", offer.dropLocation ?: JSONObject.NULL)
            put("maps_destination", mapsDestination.ifBlank { JSONObject.NULL })
            put("maps_capture_channel", mapsCaptureChannel.ifBlank { JSONObject.NULL })
            put("maps_age_sec", mapsAgeSec ?: JSONObject.NULL)
            put("maps_geocoded", mapsGeocoded)
            put("has_current_gps", hasCurrentGps)
            put("pickup_geocoded", pickupGeocoded)
            put("dest_to_pickup_km", eval.detourKm ?: JSONObject.NULL)
            put("verdict", eval.verdict.name)
            put("net_profit", eval.netProfit)
            put("net_per_km", eval.netPerKm)
            put("net_per_hour", eval.netPerHour ?: JSONObject.NULL)
            put("filter_reason", eval.filterReason ?: JSONObject.NULL)
            put("alert_filter_mode", store.alertFilterMode)
            put("overlay_permission_ok", overlayPermissionOk)
            put("banner_shown", bannerShown)
            put("tomtom_called", tomtomCalled)
            put("tomtom_ok", tomtomLeg != null)
            put("tomtom_pickup_min", tomtomLeg?.travelTimeMin ?: JSONObject.NULL)
            put("tomtom_delay_min", tomtomLeg?.trafficDelayMin ?: JSONObject.NULL)
            put("eval_latency_ms", evalLatencyMs)
            put("headline", eval.headline)
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    fun sendDriverProfileEvent(context: Context, eventType: String) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, store, source = "DriverProfile", eventType = eventType)
            put("fuel_cost_per_km", store.fuelCostPerKm)
            put("commission_pct", store.commissionPercent)
            put("min_net_per_km", store.minNetPerKm)
            put("min_net_per_hour", store.minNetPerHour)
            put("max_detour_km", store.maxDetourKm)
            put("max_extra_target_min", store.maxExtraTargetMin)
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    fun sendAppSessionEvent(
        context: Context,
        screen: String,
        permNotif: Boolean,
        permA11y: Boolean,
        permOverlay: Boolean,
        permLocation: Boolean,
        subscriptionState: String,
        daysRemaining: Int,
        todayStats: RideDashboardStats?,
        force: Boolean = false
    ) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (webhookUrl.isBlank()) return

        val now = System.currentTimeMillis()
        if (!force && (now - lastSessionLogMs) < 5 * 60_000L) return
        lastSessionLogMs = now

        val mapsAgeSec = if (store.lastMapsUpdatedMs > 0L) {
            ((now - store.lastMapsUpdatedMs) / 1000L).coerceAtLeast(0L)
        } else null

        val payload = JSONObject().apply {
            putCommonFields(this, store, source = "AppSession", eventType = "SessionHeartbeat")
            put("screen", screen)
            put("copilot_enabled", store.copilotEnabled)
            put("sound_chimes_enabled", store.soundChimesEnabled)
            put("debug_mode_enabled", store.debugModeEnabled)
            put("alert_filter_mode", store.alertFilterMode)
            put("perm_notif", permNotif)
            put("perm_a11y", permA11y)
            put("perm_overlay", permOverlay)
            put("perm_location", permLocation)
            put("granted_core_count", listOf(permNotif, permA11y, permOverlay).count { it })
            put("subscription_state", subscriptionState)
            put("days_remaining", daysRemaining)
            put("maps_destination", store.targetDestination.ifBlank { JSONObject.NULL })
            put("maps_capture_channel", store.lastMapsCaptureChannel.ifBlank { JSONObject.NULL })
            put("maps_geocode_status", store.lastMapsGeocodeStatus.ifBlank { JSONObject.NULL })
            put("maps_has_gps", store.targetLat != null && store.targetLng != null)
            put("maps_age_sec", mapsAgeSec ?: JSONObject.NULL)
            put("settings", JSONObject().apply {
                put("fuel_cost_per_km", store.fuelCostPerKm)
                put("commission_pct", store.commissionPercent)
                put("min_net_per_km", store.minNetPerKm)
                put("min_net_per_hour", store.minNetPerHour)
                put("max_detour_km", store.maxDetourKm)
                put("max_pickup_km", store.maxPickupKm)
                put("max_trip_km", store.maxTripKm)
                put("max_duration_min", store.maxDurationMin)
                put("max_extra_target_min", store.maxExtraTargetMin)
            })
            if (todayStats != null) {
                put("today_offers_seen", todayStats.seenCount)
                put("today_offers_shown", todayStats.shownCount)
                put("today_offers_filtered", todayStats.filteredOutCount)
                put("today_rides_logged", todayStats.acceptedCount)
                put("today_net_profit", todayStats.totalNet)
            }
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    fun sendOnboardingEvent(
        context: Context,
        eventType: String,
        step: Int,
        details: Map<String, Any?> = emptyMap()
    ) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, store, source = "Onboarding", eventType = eventType)
            put("step", step)
            details.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    fun sendUserActionEvent(
        context: Context,
        action: String,
        details: Map<String, Any?> = emptyMap()
    ) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, store, source = "UserAction", eventType = action)
            details.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    fun sendServiceHealthEvent(
        context: Context,
        serviceName: String,
        eventType: String,
        details: Map<String, Any?> = emptyMap()
    ) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, store, source = "ServiceHealth", eventType = eventType)
            put("service_name", serviceName)
            details.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    private fun putCommonFields(
        obj: JSONObject,
        store: ConfigStore,
        source: String,
        eventType: String
    ) {
        obj.put("event_id", UUID.randomUUID().toString())
        obj.put("session_id", processSessionId)
        obj.put("install_id", store.installId)
        obj.put("source", source)
        obj.put("event_type", eventType)
        obj.put("app_version", BuildConfig.VERSION_NAME)
        obj.put("app_version_code", BuildConfig.VERSION_CODE)
        obj.put("config_version", store.activeConfigVersion)
        obj.put("app_language", store.appLanguage)
        obj.put("android_sdk", Build.VERSION.SDK_INT)
        obj.put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
        obj.put("is_emulator", isLikelyEmulator())
        obj.put("device_alias", store.testerAlias.ifBlank { "driver_anonymous" })
        obj.put("driver_first_name", store.driverFirstName)
        obj.put("driver_phone", store.driverPhone)
        obj.put("vehicle_category", store.vehicleCategory)
        obj.put("vehicle_fuel", store.vehicleFuelType)
        obj.put("vehicle_model", store.vehicleModelName)
        obj.put("timestamp_iso", Instant.now().toString())
    }

    private fun isLikelyEmulator(): Boolean {
        val fp = Build.FINGERPRINT.lowercase()
        val model = Build.MODEL.lowercase()
        val product = Build.PRODUCT.lowercase()
        return fp.contains("generic") ||
            fp.contains("emulator") ||
            model.contains("emulator") ||
            model.contains("android sdk built for") ||
            product.contains("sdk_gphone") ||
            product.contains("emulator")
    }

    private fun postJson(url: String, payload: JSONObject, onDone: (Boolean, String) -> Unit) {
        val src = payload.optString("source")
        val evt = payload.optString("event_type")
        Log.d(TAG, "POST [$src/$evt] -> ${payload.toString().take(300)}")
        executor.execute {
            try {
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) onDone(true, "HTTP ${resp.code}")
                    else {
                        Log.w(TAG, "POST [$src/$evt] failed HTTP ${resp.code}: ${resp.message}")
                        onDone(false, "HTTP ${resp.code}: ${resp.message}")
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "POST [$src/$evt] error: ${e.message}")
                onDone(false, e.message ?: "Network error")
            }
        }
    }
}
