package com.ridecopilot

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class TrafficLegSummary(
    val travelTimeMin: Int,
    val trafficDelayMin: Int,
    val distanceKm: Double
)

object TomTomTrafficClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(1000, TimeUnit.MILLISECONDS)
        .readTimeout(1500, TimeUnit.MILLISECONDS)
        .callTimeout(1800, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private data class CacheEntry(val summary: TrafficLegSummary, val savedAtMs: Long)
    private const val CACHE_TTL_MS = 120_000L
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    fun fetchLiveLeg(
        apiKey: String,
        from: LatLngPoint,
        to: LatLngPoint
    ): TrafficLegSummary? {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return null

        val cacheKey = buildCacheKey(from, to)
        val now = System.currentTimeMillis()
        cache[cacheKey]?.let { entry ->
            if ((now - entry.savedAtMs) < CACHE_TTL_MS) {
                return entry.summary
            }
        }

        val url = String.format(
            Locale.US,
            "https://api.tomtom.com/routing/1/calculateRoute/%.5f,%.5f:%.5f,%.5f/json?key=%s&traffic=true&routeRepresentation=summaryOnly&departAt=now&travelMode=car",
            from.lat, from.lng, to.lat, to.lng, cleanKey
        )

        return runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val parsed = parseSummaryJson(body) ?: return null
                cache[cacheKey] = CacheEntry(parsed, now)
                parsed
            }
        }.getOrNull()
    }

    fun parseSummaryJson(jsonStr: String): TrafficLegSummary? {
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
                distanceKm = lengthMeters / 1000.0
            )
        }.getOrNull()
    }

    fun refineGreenEvaluation(
        baseEval: OfferEvaluation,
        destToPickup: TrafficLegSummary,
        maxPickupTrafficMin: Int,
        pickupName: String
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
            pickupMin > (maxPickupTrafficMin * 1.4).roundToInt() -> DecisionVerdict.DECLINE
            pickupMin > maxPickupTrafficMin -> DecisionVerdict.MAYBE
            else -> DecisionVerdict.ACCEPT
        }

        val newHeadline = when (newVerdict) {
            DecisionVerdict.ACCEPT -> "ACCEPT · ${baseEval.platform}"
            DecisionVerdict.MAYBE -> "MAYBE · ${baseEval.platform}"
            DecisionVerdict.DECLINE -> "DECLINE · ${baseEval.platform}"
        }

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

    private fun buildCacheKey(from: LatLngPoint, to: LatLngPoint): String {
        val r = { v: Double -> (v * 500.0).roundToInt() } // ~200m grid
        return "${r(from.lat)},${r(from.lng)}:${r(to.lat)},${r(to.lng)}"
    }
}
