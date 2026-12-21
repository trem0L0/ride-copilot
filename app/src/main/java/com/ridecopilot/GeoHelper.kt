package com.ridecopilot

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLngPoint(val lat: Double, val lng: Double)

object GeoHelper {

    @Suppress("DEPRECATION")
    fun geocodeAddress(context: Context, query: String): LatLngPoint? {
        if (query.isBlank() || !Geocoder.isPresent()) return null
        return try {
            val geocoder = Geocoder(context, Locale("en", "IN"))
            val results = geocoder.getFromLocationName(query, 1)
            val first = results?.firstOrNull() ?: return null
            LatLngPoint(first.latitude, first.longitude)
        } catch (_: Exception) {
            null
        }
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
        val providers = lm.getProviders(true)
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
