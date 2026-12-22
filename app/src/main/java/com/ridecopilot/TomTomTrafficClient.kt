package com.ridecopilot

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class TrafficLegSummary(
    val travelTimeMin: Int,
    val trafficDelayMin: Int,
    val distanceKm: Double,
    val travelMode: String = "car",
    val latencyMs: Long = 0L
)

object TomTomTrafficClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(1200, TimeUnit.MILLISECONDS)
        .readTimeout(1600, TimeUnit.MILLISECONDS)
        .callTimeout(2000, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private data class CacheEntry(val summary: TrafficLegSummary, val savedAtMs: Long)
    private const val CACHE_TTL_MS = 120_000L
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    fun travelModeForVehicle(vehicleCategoryName: String): String = when (VehicleCategory.fromName(vehicleCategoryName)) {
        VehicleCategory.BIKE_SCOOTER -> "motorcycle"
        VehicleCategory.CAR, VehicleCategory.AUTO -> "car"
    }

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    fun fetchLiveLegViaBackend(
        apiBaseUrl: String,
        from: LatLngPoint,
        to: LatLngPoint,
        travelMode: String = "car"
    ): TrafficLegSummary? {
        val base = apiBaseUrl.trim().trimEnd('/')
        if (!base.startsWith("https://")) return null
        val mode = travelMode.trim().lowercase().ifEmpty { "car" }

        val cacheKey = buildCacheKey(from, to, mode)
        val now = System.currentTimeMillis()
        cache[cacheKey]?.let { entry ->
            if ((now - entry.savedAtMs) < CACHE_TTL_MS) {
                return entry.summary.copy(latencyMs = 0L)
            }
        }

        val payload = JSONObject().apply {
            put("from_lat", from.lat)
            put("from_lng", from.lng)
            put("to_lat", to.lat)
            put("to_lng", to.lng)
            put("travel_mode", mode)
        }.toString()

        val startMs = System.currentTimeMillis()
        return runCatching {
            val reqBuilder = Request.Builder()
                .url("$base/v1/traffic/route")
                .header("User-Agent", "Tafer-Android/${BuildConfig.VERSION_NAME}")
                .post(payload.toRequestBody(JSON_MEDIA))
            if (BuildConfig.DEFAULT_APP_API_KEY.isNotBlank()) {
                reqBuilder.header("X-Tafer-Key", BuildConfig.DEFAULT_APP_API_KEY)
            }
            val req = reqBuilder.build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val root = JSONObject(body)
                val travelMin = root.optInt("travel_time_min", -1)
                if (travelMin < 0) return null
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
                val summary = TrafficLegSummary(
                    travelTimeMin = travelMin.coerceAtLeast(1),
                    trafficDelayMin = root.optInt("traffic_delay_min", 0).coerceAtLeast(0),
                    distanceKm = root.optDouble("distance_km", 0.0).coerceAtLeast(0.0),
                    travelMode = root.optString("travel_mode", mode),
                    latencyMs = elapsed
                )
                cache[cacheKey] = CacheEntry(summary, System.currentTimeMillis())
                summary
            }
        }.getOrNull()
    }

    fun fetchLiveLeg(
        apiKey: String,
        from: LatLngPoint,
        to: LatLngPoint,
        travelMode: String = "car"
    ): TrafficLegSummary? {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return null
        val mode = travelMode.trim().lowercase().ifEmpty { "car" }

        val cacheKey = buildCacheKey(from, to, mode)
        val now = System.currentTimeMillis()
        cache[cacheKey]?.let { entry ->
            if ((now - entry.savedAtMs) < CACHE_TTL_MS) {
                return entry.summary.copy(latencyMs = 0L)
            }
        }

        val url = String.format(
            Locale.US,
            "https://api.tomtom.com/routing/1/calculateRoute/%.5f,%.5f:%.5f,%.5f/json?key=%s&traffic=true&routeRepresentation=summaryOnly&departAt=now&travelMode=%s",
            from.lat, from.lng, to.lat, to.lng, cleanKey, mode
        )

        val startMs = System.currentTimeMillis()
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
                val parsed = parseSummaryJson(body, travelMode = mode, latencyMs = elapsed) ?: return null
                cache[cacheKey] = CacheEntry(parsed, System.currentTimeMillis())
                parsed
            }
        }.getOrNull()
    }

    fun parseSummaryJson(
        jsonStr: String,
        travelMode: String = "car",
        latencyMs: Long = 0L
    ): TrafficLegSummary? {
        return runCatching {
            val root = JSONObject(jsonStr)
            val routes = root.optJSONArray("routes") ?: return null
            if (routes.length() == 0) return null
            val summary = routes.getJSONObject(0).optJSONObject("summary") ?: return null
            val travelSec = summary.optInt("travelTimeInSeconds", -1)
            if (travelSec < 0) return null
            val delaySec = summary.optInt("trafficDelayInSeconds", 0).coerceAtLeast(0)
            val lengthMeters = summary.optInt("lengthInMeters", 0).coerceAtLeast(0)
            TrafficLegSummary(
                travelTimeMin = (travelSec / 60.0).roundToInt().coerceAtLeast(1),
                trafficDelayMin = (delaySec / 60.0).roundToInt(),
                distanceKm = lengthMeters / 1000.0,
                travelMode = travelMode,
                latencyMs = latencyMs
            )
        }.getOrNull()
    }

    fun refineGreenEvaluation(
        baseEval: OfferEvaluation,
        destToPickup: TrafficLegSummary,
        maxPickupTrafficMin: Int,
        pickupName: String,
        declineMultiplier: Double = 1.4,
        appLanguage: String = "en"
    ): OfferEvaluation {
        val pickupMin = destToPickup.travelTimeMin
        val distRounded = (destToPickup.distanceKm * 10.0).roundToInt() / 10.0
        val delayTag = if (destToPickup.trafficDelayMin >= 2) {
            " (+${destToPickup.trafficDelayMin}m jam)"
        } else {
            ""
        }
        val pickupShort = pickupName.substringBefore(",").trim().ifBlank { "pickup" }

        val newVerdict = when {
            pickupMin > (maxPickupTrafficMin * declineMultiplier).roundToInt() -> DecisionVerdict.DECLINE
            pickupMin > maxPickupTrafficMin -> DecisionVerdict.MAYBE
            else -> DecisionVerdict.ACCEPT
        }

        val newHeadline = RouteAndProfitCalculator.formatHeadline(newVerdict, baseEval.platform, appLanguage)

        val trafficLine = when (newVerdict) {
            DecisionVerdict.ACCEPT -> "TomTom live: $pickupMin min to $pickupShort ($distRounded km)$delayTag"
            DecisionVerdict.MAYBE -> "Traffic to pickup: $pickupMin min ($distRounded km)$delayTag · limit ${maxPickupTrafficMin}m"
            DecisionVerdict.DECLINE -> "Heavy traffic to pickup: $pickupMin min ($distRounded km)$delayTag"
        }

        val firstLine = baseEval.subtitle.substringBefore("\n")
        val newSubtitle = "$firstLine\n$trafficLine"
        val newVoice = when (newVerdict) {
            DecisionVerdict.ACCEPT -> baseEval.voiceText
            DecisionVerdict.MAYBE -> "Caution, $pickupMin minutes in traffic to next pickup"
            DecisionVerdict.DECLINE -> "Decline, $pickupMin minutes in heavy traffic to next pickup"
        }

        return baseEval.copy(
            verdict = newVerdict,
            headline = newHeadline,
            subtitle = newSubtitle,
            voiceText = newVoice,
            filterReason = if (newVerdict != DecisionVerdict.ACCEPT) trafficLine else null
        )
    }

    fun clearCache() {
        cache.clear()
    }

    private fun buildCacheKey(from: LatLngPoint, to: LatLngPoint, mode: String): String {
        val r = { v: Double -> (v * 500.0).roundToInt() } // ~200m grid
        return "$mode:${r(from.lat)},${r(from.lng)}:${r(to.lat)},${r(to.lng)}"
    }
}
