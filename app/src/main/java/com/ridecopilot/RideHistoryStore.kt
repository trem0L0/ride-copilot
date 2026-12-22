package com.ridecopilot

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

data class RideLogEntry(
    val id: String,
    val timestampMs: Long,
    val platform: String,
    val grossFare: Double,
    val netProfit: Double,
    val totalKm: Double,
    val netPerKm: Double,
    val currencySymbol: String,
    val verdict: String,
    val dropLocation: String,
    val accepted: Boolean,
    val pickupLocation: String = "",
    val mapsDestination: String = "",
    val destToPickupKm: Double? = null,
    val bannerShown: Boolean = true,
    val filterNote: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestamp_ms", timestampMs)
        put("platform", platform)
        put("gross_fare", grossFare)
        put("net_profit", netProfit)
        put("total_km", totalKm)
        put("net_per_km", netPerKm)
        put("currency", currencySymbol)
        put("verdict", verdict)
        put("drop_location", dropLocation)
        put("accepted", accepted)
        put("pickup_location", pickupLocation)
        put("maps_destination", mapsDestination)
        if (destToPickupKm != null) put("dest_to_pickup_km", destToPickupKm) else put("dest_to_pickup_km", JSONObject.NULL)
        put("banner_shown", bannerShown)
        put("filter_note", filterNote)
    }

    companion object {
        fun fromJson(obj: JSONObject): RideLogEntry? = runCatching {
            val dpk = if (obj.has("dest_to_pickup_km") && !obj.isNull("dest_to_pickup_km")) {
                obj.optDouble("dest_to_pickup_km")
            } else null
            RideLogEntry(
                id = obj.optString("id", UUID.randomUUID().toString()),
                timestampMs = obj.optLong("timestamp_ms", System.currentTimeMillis()),
                platform = obj.optString("platform", "Ride"),
                grossFare = obj.optDouble("gross_fare", 0.0),
                netProfit = obj.optDouble("net_profit", 0.0),
                totalKm = obj.optDouble("total_km", 0.0),
                netPerKm = obj.optDouble("net_per_km", 0.0),
                currencySymbol = obj.optString("currency", "₹"),
                verdict = obj.optString("verdict", "MAYBE"),
                dropLocation = obj.optString("drop_location", ""),
                accepted = obj.optBoolean("accepted", false),
                pickupLocation = obj.optString("pickup_location", ""),
                mapsDestination = obj.optString("maps_destination", ""),
                destToPickupKm = dpk,
                bannerShown = obj.optBoolean("banner_shown", true),
                filterNote = obj.optString("filter_note", "")
            )
        }.getOrNull()
    }
}

data class RideDashboardStats(
    val seenCount: Int,
    val acceptedCount: Int,
    val declinedCount: Int,
    val totalGross: Double,
    val totalNet: Double,
    val totalKm: Double,
    val avgNetPerKm: Double,
    val byPlatform: Map<String, Pair<Int, Double>>,
    val shownCount: Int = 0,
    val filteredOutCount: Int = 0
)

class RideHistoryStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAll(): List<RideLogEntry> = synchronized(HISTORY_LOCK) {
        val raw = prefs.getString(KEY_HISTORY_JSON, "[]") ?: "[]"
        if (raw == memoRaw) return memoEntries
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<RideLogEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            RideLogEntry.fromJson(obj)?.let { out.add(it) }
        }
        memoRaw = raw
        memoEntries = out
        out
    }

    fun recordOffer(
        eval: OfferEvaluation,
        dropLocation: String,
        currencySymbol: String,
        accepted: Boolean = false,
        pickupLocation: String = "",
        mapsDestination: String = "",
        bannerShown: Boolean = true,
        filterNote: String = ""
    ): RideLogEntry {
        val entry = RideLogEntry(
            id = UUID.randomUUID().toString(),
            timestampMs = System.currentTimeMillis(),
            platform = eval.platform,
            grossFare = eval.grossFare,
            netProfit = eval.netProfit,
            totalKm = eval.totalKm,
            netPerKm = eval.netPerKm,
            currencySymbol = currencySymbol,
            verdict = eval.verdict.name,
            dropLocation = dropLocation.ifBlank { "Destination" },
            accepted = accepted,
            pickupLocation = pickupLocation,
            mapsDestination = mapsDestination,
            destToPickupKm = eval.detourKm,
            bannerShown = bannerShown,
            filterNote = filterNote
        )
        synchronized(HISTORY_LOCK) {
            val updated = buildList {
                add(entry)
                addAll(getAll().take(MAX_ENTRIES - 1))
            }
            saveAll(updated)
        }
        return entry
    }

    fun updateEntryFilterNote(
        id: String,
        verdict: String,
        filterNote: String,
        bannerShown: Boolean? = null
    ) = synchronized(HISTORY_LOCK) {
        val list = getAll().map { entry ->
            if (entry.id == id) {
                entry.copy(
                    verdict = verdict,
                    filterNote = filterNote,
                    bannerShown = bannerShown ?: entry.bannerShown
                )
            } else {
                entry
            }
        }
        saveAll(list)
    }

    fun markLastAccepted(): Boolean = synchronized(HISTORY_LOCK) {
        val list = getAll().toMutableList()
        if (list.isEmpty()) return false
        list[0] = list[0].copy(accepted = true)
        saveAll(list)
        true
    }

    fun markAcceptedById(id: String?): Boolean = synchronized(HISTORY_LOCK) {
        if (id.isNullOrBlank()) return markLastAccepted()
        var found = false
        val updated = getAll().map { entry ->
            if (entry.id == id) {
                found = true
                entry.copy(accepted = true)
            } else {
                entry
            }
        }
        if (found) {
            saveAll(updated)
            true
        } else {
            markLastAccepted()
        }
    }

    fun toggleAccepted(id: String) = synchronized(HISTORY_LOCK) {
        val list = getAll().map { entry ->
            if (entry.id == id) entry.copy(accepted = !entry.accepted) else entry
        }
        saveAll(list)
    }

    fun computeTodayStats(): RideDashboardStats = computeStats(getAll(), startOfTodayMs())

    fun exportCsvToFile(context: Context): java.io.File {
        val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
        val file = java.io.File(dir, "tafer_rides.csv")
        val sb = StringBuilder()
        sb.appendLine("timestamp,platform,verdict,accepted,currency,gross_fare,net_profit,total_km,net_per_km,pickup,drop,maps_dest,dest_to_pickup_km,filter_note")
        val isoFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        for (e in getAll()) {
            val ts = Instant.ofEpochMilli(e.timestampMs).atZone(ZoneId.systemDefault()).format(isoFmt)
            sb.append(csvEscape(ts)).append(',')
                .append(csvEscape(e.platform)).append(',')
                .append(csvEscape(e.verdict)).append(',')
                .append(e.accepted).append(',')
                .append(csvEscape(e.currencySymbol)).append(',')
                .append(String.format(java.util.Locale.US, "%.2f", e.grossFare)).append(',')
                .append(String.format(java.util.Locale.US, "%.2f", e.netProfit)).append(',')
                .append(String.format(java.util.Locale.US, "%.2f", e.totalKm)).append(',')
                .append(String.format(java.util.Locale.US, "%.2f", e.netPerKm)).append(',')
                .append(csvEscape(e.pickupLocation)).append(',')
                .append(csvEscape(e.dropLocation)).append(',')
                .append(csvEscape(e.mapsDestination)).append(',')
                .append(e.destToPickupKm?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "").append(',')
                .appendLine(csvEscape(e.filterNote))
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    private fun csvEscape(raw: String): String {
        if (raw.isEmpty()) return ""
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        return if (needsQuotes) "\"${raw.replace("\"", "\"\"")}\"" else raw
    }

    fun clearAll() = synchronized(HISTORY_LOCK) {
        memoRaw = "[]"
        memoEntries = emptyList()
        prefs.edit().putString(KEY_HISTORY_JSON, "[]").apply()
    }

    private fun saveAll(entries: List<RideLogEntry>) {
        val trimmed = entries.take(MAX_ENTRIES)
        val arr = JSONArray()
        trimmed.forEach { arr.put(it.toJson()) }
        val encoded = arr.toString()
        memoRaw = encoded
        memoEntries = trimmed
        prefs.edit().putString(KEY_HISTORY_JSON, encoded).apply()
    }

    companion object {
        private const val PREFS_NAME = "ride_copilot_history"
        private const val KEY_HISTORY_JSON = "history_json"
        private const val MAX_ENTRIES = 100
        private val HISTORY_LOCK = Any()
        @Volatile private var memoRaw: String? = null
        @Volatile private var memoEntries: List<RideLogEntry> = emptyList()
        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

        fun startOfTodayMs(): Long =
            LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

        fun formatTime(timestampMs: Long): String =
            Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()).format(TIME_FMT)

        fun computeStats(entries: List<RideLogEntry>, sinceMs: Long = 0L): RideDashboardStats {
            val filtered = entries.filter { it.timestampMs >= sinceMs }
            val accepted = filtered.filter { it.accepted }
            val totalGross = accepted.sumOf { it.grossFare }
            val totalNet = accepted.sumOf { it.netProfit }
            val totalKm = accepted.sumOf { it.totalKm }
            val avgNetKm = if (totalKm > 0.0) totalNet / totalKm else 0.0

            val byPlatform = linkedMapOf<String, Pair<Int, Double>>()
            for (item in accepted) {
                val prev = byPlatform[item.platform] ?: (0 to 0.0)
                byPlatform[item.platform] = (prev.first + 1) to (prev.second + item.netProfit)
            }

            val shownCount = filtered.count { it.bannerShown }
            val filteredOutCount = filtered.size - shownCount
            return RideDashboardStats(
                seenCount = filtered.size,
                acceptedCount = accepted.size,
                declinedCount = filtered.size - accepted.size,
                totalGross = totalGross,
                totalNet = totalNet,
                totalKm = totalKm,
                avgNetPerKm = avgNetKm,
                byPlatform = byPlatform,
                shownCount = shownCount,
                filteredOutCount = filteredOutCount
            )
        }
    }
}
