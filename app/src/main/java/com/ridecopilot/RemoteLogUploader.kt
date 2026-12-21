package com.ridecopilot

import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object RemoteLogUploader {

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val executor = Executors.newSingleThreadExecutor()

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var lastUploadHash: Int = 0

    @Volatile
    private var lastUploadMs: Long = 0L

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
            putDriverFields(this, store)
            put("app_version", BuildConfig.VERSION_NAME)
            put("config_version", configVersion)
            put("source", source)
            put("package_name", packageName)
            put("parsed_ok", parsedOffer != null)
            if (parsedOffer != null) {
                put("parsed_offer", JSONObject().apply {
                    put("platform", parsedOffer.platform)
                    put("fare", parsedOffer.fareAmount)
                    put("currency", parsedOffer.currencySymbol ?: JSONObject.NULL)
                    put("pickup_km", parsedOffer.pickupKm)
                    put("trip_km", parsedOffer.tripKm)
                    put("pickup_location", parsedOffer.pickupLocation ?: JSONObject.NULL)
                    put("drop_location", parsedOffer.dropLocation ?: JSONObject.NULL)
                })
            } else {
                put("parsed_offer", JSONObject.NULL)
            }
            put("lines", JSONArray(lines.take(30)))
            put("timestamp_iso", Instant.now().toString())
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
            putDriverFields(this, store)
            put("app_version", BuildConfig.VERSION_NAME)
            put("config_version", store.activeConfigVersion)
            put("source", "TestPing")
            put("package_name", "com.rapido.captain")
            put("parsed_ok", true)
            put("lines", JSONArray(listOf("Rapido Captain", "₹145", "1.1 km away", "6.4 km", "Accept")))
            put("timestamp_iso", Instant.now().toString())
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
            putDriverFields(this, store)
            put("app_version", BuildConfig.VERSION_NAME)
            put("source", "Billing")
            put("event_type", eventType)
            details.forEach { (k, v) -> put(k, v) }
            put("timestamp_iso", Instant.now().toString())
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    @Volatile
    private var lastMapsLogKey: String = ""

    @Volatile
    private var lastMapsLogMs: Long = 0L

    fun sendMapsNavEvent(
        context: Context,
        raw: RawMapsNotification,
        parsed: ParsedMapsNavigation?,
        geocodeOk: Boolean,
        point: LatLngPoint?
    ) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (!store.debugModeEnabled || webhookUrl.isBlank()) return

        val key = "${parsed?.destination ?: "NONE"}|$geocodeOk"
        val now = System.currentTimeMillis()
        if (key == lastMapsLogKey && (now - lastMapsLogMs) < 30_000L) return
        lastMapsLogKey = key
        lastMapsLogMs = now

        val payload = JSONObject().apply {
            putDriverFields(this, store)
            put("app_version", BuildConfig.VERSION_NAME)
            put("source", "GoogleMapsNav")
            put("maps_parsed_ok", parsed != null)
            put("maps_destination", parsed?.destination ?: JSONObject.NULL)
            put("maps_eta", parsed?.eta ?: JSONObject.NULL)
            put("maps_geocode_ok", geocodeOk)
            put("maps_lat", point?.lat ?: JSONObject.NULL)
            put("maps_lng", point?.lng ?: JSONObject.NULL)
            put("raw_title", raw.title ?: JSONObject.NULL)
            put("raw_text", raw.text ?: JSONObject.NULL)
            put("raw_subtext", raw.subText ?: JSONObject.NULL)
            put("raw_bigtext", raw.bigText ?: JSONObject.NULL)
            put("timestamp_iso", Instant.now().toString())
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    fun sendOfferDecisionEvent(
        context: Context,
        offer: ParsedRideOffer,
        eval: OfferEvaluation,
        mapsDestination: String,
        mapsGeocoded: Boolean,
        pickupGeocoded: Boolean,
        overlayPermissionOk: Boolean,
        bannerShown: Boolean,
        tomtomCalled: Boolean,
        tomtomLeg: TrafficLegSummary?
    ) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (!store.debugModeEnabled || webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putDriverFields(this, store)
            put("app_version", BuildConfig.VERSION_NAME)
            put("source", "OfferDecision")
            put("platform", offer.platform)
            put("fare", offer.fareAmount)
            put("pickup_km", offer.pickupKm)
            put("trip_km", offer.tripKm)
            put("duration_min", offer.durationMin ?: JSONObject.NULL)
            put("pickup_location", offer.pickupLocation ?: JSONObject.NULL)
            put("drop_location", offer.dropLocation ?: JSONObject.NULL)
            put("maps_destination", mapsDestination.ifBlank { JSONObject.NULL })
            put("maps_geocoded", mapsGeocoded)
            put("pickup_geocoded", pickupGeocoded)
            put("dest_to_pickup_km", eval.detourKm ?: JSONObject.NULL)
            put("verdict", eval.verdict.name)
            put("net_profit", eval.netProfit)
            put("net_per_km", eval.netPerKm)
            put("net_per_hour", eval.netPerHour ?: JSONObject.NULL)
            put("filter_reason", eval.filterReason ?: JSONObject.NULL)
            put("overlay_permission_ok", overlayPermissionOk)
            put("banner_shown", bannerShown)
            put("tomtom_called", tomtomCalled)
            put("tomtom_ok", tomtomLeg != null)
            put("tomtom_pickup_min", tomtomLeg?.travelTimeMin ?: JSONObject.NULL)
            put("tomtom_delay_min", tomtomLeg?.trafficDelayMin ?: JSONObject.NULL)
            put("headline", eval.headline)
            put("timestamp_iso", Instant.now().toString())
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    fun sendDriverProfileEvent(context: Context, eventType: String) {
        val store = ConfigStore(context.applicationContext)
        val webhookUrl = store.logWebhookUrl
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putDriverFields(this, store)
            put("app_version", BuildConfig.VERSION_NAME)
            put("source", "DriverProfile")
            put("event_type", eventType)
            put("timestamp_iso", Instant.now().toString())
        }
        postJson(webhookUrl, payload) { _, _ -> }
    }

    private fun putDriverFields(obj: JSONObject, store: ConfigStore) {
        obj.put("device_alias", store.testerAlias.ifBlank { "driver_anonymous" })
        obj.put("driver_first_name", store.driverFirstName)
        obj.put("driver_phone", store.driverPhone)
        obj.put("vehicle_category", store.vehicleCategory)
        obj.put("vehicle_fuel", store.vehicleFuelType)
        obj.put("vehicle_model", store.vehicleModelName)
    }

    private fun postJson(url: String, payload: JSONObject, onDone: (Boolean, String) -> Unit) {
        executor.execute {
            try {
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) onDone(true, "HTTP ${resp.code}")
                    else onDone(false, "HTTP ${resp.code}: ${resp.message}")
                }
            } catch (e: Exception) {
                onDone(false, e.message ?: "Network error")
            }
        }
    }
}
