package com.ridecopilot

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLngPoint(val lat: Double, val lng: Double)

object GeoHelper {

    private data class CachedPoint(val point: LatLngPoint?, val savedAtMs: Long)
    private const val CACHE_TTL_MS = 30 * 60_000L
    private const val FAILURE_TTL_MS = 90_000L
    private const val MAX_CACHE_ENTRIES = 250
    private val geocodeCache = ConcurrentHashMap<String, CachedPoint>()

    @Suppress("DEPRECATION")
    fun geocodeAddress(
        context: Context,
        query: String,
        biasNear: LatLngPoint? = null
    ): LatLngPoint? {
        val cleaned = query.trim()
        if (cleaned.isBlank() || !Geocoder.isPresent()) return null

        val refPoint = biasNear ?: getLastKnownLocation(context) ?: run {
            val cfg = ConfigStore(context.applicationContext)
            val tLat = cfg.targetLat
            val tLng = cfg.targetLng
            if (tLat != null && tLng != null) LatLngPoint(tLat, tLng) else null
        }

        val biasBucket = refPoint?.let { "${(it.lat * 10).roundToInt()},${(it.lng * 10).roundToInt()}" } ?: "global"
        val cacheKey = "${cleaned.lowercase()}|$biasBucket"
        val now = System.currentTimeMillis()
        geocodeCache[cacheKey]?.let { entry ->
            val ttl = if (entry.point != null) CACHE_TTL_MS else FAILURE_TTL_MS
            if (now - entry.savedAtMs < ttl) {
                return entry.point
            }
        }

        val resolved = try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val localMatch = if (refPoint != null) {
                runCatching {
                    geocoder.getFromLocationName(
                        cleaned,
                        1,
                        (refPoint.lat - 0.55).coerceAtLeast(-89.9),
                        (refPoint.lng - 0.55).coerceAtLeast(-179.9),
                        (refPoint.lat + 0.55).coerceAtMost(89.9),
                        (refPoint.lng + 0.55).coerceAtMost(179.9)
                    )?.firstOrNull()
                }.getOrNull()
            } else null

            val addr = localMatch ?: geocoder.getFromLocationName(cleaned, 1)?.firstOrNull()
            addr?.let { LatLngPoint(it.latitude, it.longitude) }
        } catch (_: Exception) {
            null
        }

        if (geocodeCache.size >= MAX_CACHE_ENTRIES) {
            geocodeCache.clear()
        }
        geocodeCache[cacheKey] = CachedPoint(resolved, now)
        return resolved
    }

    fun clearCache() {
        geocodeCache.clear()
    }

    fun getLastKnownLocation(context: Context): LatLngPoint? {
        val hasFine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) return null

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = runCatching { lm.getProviders(true) }.getOrNull() ?: return null
        var best: Location? = null
        for (provider in providers) {
            val loc = try {
                lm.getLastKnownLocation(provider)
            } catch (_: SecurityException) {
                null
            } ?: continue
            if (best == null || loc.accuracy < best.accuracy) {
                best = loc
            }
        }
        return best?.let { LatLngPoint(it.latitude, it.longitude) }
    }

    fun distanceKm(a: LatLngPoint, b: LatLngPoint): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val sinLat = sin(dLat / 2)
        val sinLng = sin(dLng / 2)
        val h = sinLat * sinLat +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sinLng * sinLng
        val c = 2 * atan2(sqrt(h), sqrt(1 - h))
        return earthRadiusKm * c
    }
}
