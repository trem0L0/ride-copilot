package com.ridecopilot

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object RemoteLogUploader {

    private const val TAG = "RideCopilotLog"
    private const val QUEUE_PREFS_NAME = "ride_copilot_pending_logs"
    private const val KEY_PENDING_QUEUE = "pending_queue_json"
    private val QUEUE_LOCK = Any()

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val executor = Executors.newSingleThreadExecutor()
    private val processSessionId: String = UUID.randomUUID().toString().take(12)

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var lastParsedUploadHash: Int = 0

    @Volatile
    private var lastParsedUploadMs: Long = 0L

    @Volatile
    private var lastUnparsedSkeletonHash: Int = 0

    @Volatile
    private var lastUnparsedUploadMs: Long = 0L

    @Volatile
    private var lastMapsLogKey: String = ""

    @Volatile
    private var lastMapsLogMs: Long = 0L

    @Volatile
    private var lastSessionLogMs: Long = 0L

    fun pendingQueueCount(context: Context): Int {
        synchronized(QUEUE_LOCK) {
            val prefs = context.applicationContext.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_PENDING_QUEUE, "[]") ?: "[]"
            return runCatching { JSONArray(raw).length() }.getOrDefault(0)
        }
    }

    fun uploadCapture(
        context: Context,
        source: String,
        packageName: String,
        lines: List<String>,
        parsedOffer: ParsedRideOffer?,
        configVersion: String,
        diagnosis: OfferParseDiagnosis? = null
    ) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        if (!store.isRawCaptureActive(remoteCfg)) return

        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        val now = System.currentTimeMillis()
        if (parsedOffer != null) {
            val hash = (packageName + lines.joinToString("|")).hashCode()
            val dedupeMs = remoteCfg.telemetry.offerDedupeSec * 1000L
            if (hash == lastParsedUploadHash && (now - lastParsedUploadMs) < dedupeMs) return
            lastParsedUploadHash = hash
            lastParsedUploadMs = now
        } else {
            val skeletonHash = RideOfferParser.normalizeForUnparsedSignature(packageName, lines)
            val dedupeMs = remoteCfg.telemetry.unparsedDedupeSec * 1000L
            if (skeletonHash == lastUnparsedSkeletonHash && (now - lastUnparsedUploadMs) < dedupeMs) return
            lastUnparsedSkeletonHash = skeletonHash
            lastUnparsedUploadMs = now
        }

        val payload = JSONObject().apply {
            putCommonFields(
                obj = this,
                context = appCtx,
                store = store,
                source = source,
                eventType = if (parsedOffer != null) "OfferParsed" else "RawUnparsed"
            )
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
                    put("has_pickup_location", !parsedOffer.pickupLocation.isNullOrBlank())
                    put("has_drop_location", !parsedOffer.dropLocation.isNullOrBlank())
                })
            } else {
                put("parsed_offer", JSONObject.NULL)
                put("parse_fail_reason", diagnosis?.failReason ?: "unknown")
                put("matched_triggers", JSONArray(diagnosis?.matchedTriggers ?: emptyList<String>()))
                put("extracted_fare", diagnosis?.extractedFare ?: JSONObject.NULL)
                put("extracted_distances_km", JSONArray(diagnosis?.extractedDistancesKm ?: emptyList<Double>()))
            }
            put("line_count", lines.size)
            put("lines", JSONArray(lines.take(35).map { redactPii(it) }))
        }

        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload) { _, _ -> }
    }

    fun sendTestLog(context: Context, onDone: (Boolean, String) -> Unit) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) {
            onDone(false, "Log webhook URL is not set")
            return
        }

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "TestPing", eventType = "TestPing")
            put("package_name", "com.rapido.captain")
            put("parsed_ok", true)
            put("queued_before_ping", pendingQueueCount(appCtx))
            put("active_settings", JSONObject(store.settingsSnapshotMap()))
            put("lines", JSONArray(listOf("Rapido Captain", "${store.currencySymbol}145", "1.1 km away", "6.4 km", "Accept")))
        }

        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload, onDone)
    }

    fun sendBillingEvent(
        context: Context,
        eventType: String,
        details: Map<String, Any>
    ) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        if (!store.isTelemetryActive(remoteCfg)) return
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "Billing", eventType = eventType)
            details.forEach { (k, v) -> put(k, v) }
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload) { _, _ -> }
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
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        if (!store.isTelemetryActive(remoteCfg)) return
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        if (parsed == null) return // Avoid waking radio for non-navigation Maps UI frames
        val isEtaOnly = parsed.destination.isNullOrBlank()
        val dedupeMs = if (isEtaOnly) {
            maxOf(remoteCfg.telemetry.mapsDedupeSec * 1000L, 180_000L)
        } else {
            remoteCfg.telemetry.mapsDedupeSec * 1000L
        }
        val key = if (isEtaOnly) {
            "$captureChannel|ETA_ONLY|$geocodeOk"
        } else {
            "$captureChannel|${parsed.destination}|$geocodeOk"
        }
        val now = System.currentTimeMillis()
        if (key == lastMapsLogKey && (now - lastMapsLogMs) < dedupeMs) return
        lastMapsLogKey = key
        lastMapsLogMs = now

        val payload = JSONObject().apply {
            putCommonFields(
                this,
                appCtx,
                store,
                source = "GoogleMapsNav",
                eventType = when {
                    parsed.destination.isNullOrBlank() -> "MapsEtaOnly"
                    geocodeOk -> "MapsDestinationGeocoded"
                    else -> "MapsDestinationGeocodeFailed"
                }
            )
            put("capture_channel", captureChannel)
            put("maps_parsed_ok", true)
            put("has_maps_destination", !parsed.destination.isNullOrBlank())
            put("maps_eta_min", parsed.etaMinutes ?: JSONObject.NULL)
            put("maps_geocode_ok", geocodeOk)
            put("has_maps_coords", point != null)
            put("is_ongoing", raw?.isOngoing ?: JSONObject.NULL)
            put("notif_channel_id", raw?.channelId ?: JSONObject.NULL)
            put("notif_category", raw?.category ?: JSONObject.NULL)
            put("raw_ui_line_count", rawUiLines.size)
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload) { _, _ -> }
    }

    fun sendOfferDecisionEvent(
        context: Context,
        sourceLabel: String,
        entryId: String,
        offer: ParsedRideOffer,
        stage1Verdict: DecisionVerdict,
        eval: OfferEvaluation,
        mapsDestination: String,
        mapsCaptureChannel: String,
        mapsAgeSec: Long?,
        targetPoint: LatLngPoint?,
        currentPoint: LatLngPoint?,
        pickupPoint: LatLngPoint?,
        overlayPermissionOk: Boolean,
        bannerShown: Boolean,
        soundPlayed: Boolean,
        tomtomCalled: Boolean,
        tomtomLeg: TrafficLegSummary?,
        evalLatencyMs: Long
    ) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        if (!store.isTelemetryActive(remoteCfg)) return
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "OfferDecision", eventType = "OfferEvaluated")
            put("entry_id", entryId)
            put("capture_source", sourceLabel)
            put("platform", offer.platform)
            put("currency", offer.currencySymbol ?: store.currencySymbol)
            put("fare", offer.fareAmount)
            put("commission_amount", eval.commissionAmount)
            put("fuel_cost", eval.fuelCost)
            put("pickup_km", offer.pickupKm)
            put("effective_pickup_km", eval.effectivePickupKm)
            put("trip_km", offer.tripKm)
            put("total_km", eval.totalKm)
            put("duration_min", offer.durationMin ?: JSONObject.NULL)
            put("has_pickup_location", !offer.pickupLocation.isNullOrBlank())
            put("has_drop_location", !offer.dropLocation.isNullOrBlank())
            put("has_maps_destination", mapsDestination.isNotBlank())
            put("maps_capture_channel", mapsCaptureChannel.ifBlank { JSONObject.NULL })
            put("maps_age_sec", mapsAgeSec ?: JSONObject.NULL)
            put("maps_geocoded", targetPoint != null)
            put("has_current_gps", currentPoint != null)
            put("pickup_geocoded", pickupPoint != null)
            put("dest_to_pickup_km", eval.detourKm ?: JSONObject.NULL)
            put("stage1_verdict", stage1Verdict.name)
            put("verdict", eval.verdict.name)
            put("tomtom_downgraded", stage1Verdict != eval.verdict)
            put("net_profit", eval.netProfit)
            put("net_per_km", eval.netPerKm)
            put("net_per_hour", eval.netPerHour ?: JSONObject.NULL)
            put("filter_reason", eval.filterReason ?: JSONObject.NULL)
            put("alert_filter_mode", store.alertFilterMode)
            put("overlay_permission_ok", overlayPermissionOk)
            put("banner_shown", bannerShown)
            put("sound_played", soundPlayed)
            put("voice_alerts_enabled", store.voiceAlertsEnabled)
            put("tomtom_called", tomtomCalled)
            put("tomtom_ok", tomtomLeg != null)
            put("tomtom_travel_mode", tomtomLeg?.travelMode ?: TomTomTrafficClient.travelModeForVehicle(store.vehicleCategory))
            put("tomtom_pickup_min", tomtomLeg?.travelTimeMin ?: JSONObject.NULL)
            put("tomtom_delay_min", tomtomLeg?.trafficDelayMin ?: JSONObject.NULL)
            put("tomtom_distance_km", tomtomLeg?.distanceKm ?: JSONObject.NULL)
            put("tomtom_latency_ms", tomtomLeg?.latencyMs ?: JSONObject.NULL)
            put("eval_latency_ms", evalLatencyMs)
            put("headline", eval.headline)
            put("active_settings", JSONObject(store.settingsSnapshotMap()))
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload) { _, _ -> }
    }

    fun sendDriverProfileEvent(context: Context, eventType: String) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        if (!store.isTelemetryActive(remoteCfg)) return
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "DriverProfile", eventType = eventType)
            put("active_settings", JSONObject(store.settingsSnapshotMap()))
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload) { _, _ -> }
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
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        store.lastActiveScreen = screen
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        if (!store.isTelemetryActive(remoteCfg)) return
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        val now = System.currentTimeMillis()
        val intervalMs = remoteCfg.telemetry.heartbeatIntervalSec * 1000L
        if (!force && (now - lastSessionLogMs) < intervalMs) return
        lastSessionLogMs = now

        val mapsAgeSec = if (store.lastMapsUpdatedMs > 0L) {
            ((now - store.lastMapsUpdatedMs) / 1000L).coerceAtLeast(0L)
        } else null

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "AppSession", eventType = "SessionHeartbeat")
            put("screen", screen)
            put("copilot_enabled", store.copilotEnabled)
            put("sound_chimes_enabled", store.soundChimesEnabled)
            put("voice_alerts_enabled", store.voiceAlertsEnabled)
            put("debug_mode_enabled", store.debugModeEnabled)
            put("alert_filter_mode", store.alertFilterMode)
            put("overlay_position_mode", store.overlayPositionMode)
            put("overlay_duration_sec", store.overlayDurationSec)
            put("perm_notif", permNotif)
            put("perm_a11y", permA11y)
            put("perm_overlay", permOverlay)
            put("perm_location", permLocation)
            put("granted_core_count", listOf(permNotif, permA11y, permOverlay).count { it })
            put("subscription_state", subscriptionState)
            put("days_remaining", daysRemaining)
            put("applied_promo", store.appliedPromoCode.ifBlank { JSONObject.NULL })
            put("has_maps_destination", store.targetDestination.isNotBlank())
            put("maps_capture_channel", store.lastMapsCaptureChannel.ifBlank { JSONObject.NULL })
            put("maps_geocode_status", store.lastMapsGeocodeStatus.ifBlank { JSONObject.NULL })
            put("maps_has_gps", store.targetLat != null && store.targetLng != null)
            put("maps_age_sec", mapsAgeSec ?: JSONObject.NULL)
            put("pending_log_queue_size", pendingQueueCount(appCtx))
            put("total_logs_sent", store.totalLogsSentCount)
            put("settings", JSONObject(store.settingsSnapshotMap()))
            if (todayStats != null) {
                put("today_offers_seen", todayStats.seenCount)
                put("today_offers_shown", todayStats.shownCount)
                put("today_offers_filtered", todayStats.filteredOutCount)
                put("today_rides_logged", todayStats.acceptedCount)
                put("today_gross_fare", todayStats.totalGross)
                put("today_net_profit", todayStats.totalNet)
                put("today_total_km", todayStats.totalKm)
            }
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload) { _, _ -> }
    }

    fun sendOnboardingEvent(
        context: Context,
        eventType: String,
        step: Int,
        details: Map<String, Any?> = emptyMap()
    ) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        store.lastActiveScreen = "OnboardingStep$step"
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        if (!store.isTelemetryActive(remoteCfg)) return
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "Onboarding", eventType = eventType)
            put("step", step)
            details.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload) { _, _ -> }
    }

    fun sendUserActionEvent(
        context: Context,
        action: String,
        details: Map<String, Any?> = emptyMap()
    ) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        if (!store.isTelemetryActive(remoteCfg)) return
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "UserAction", eventType = action)
            details.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload) { _, _ -> }
    }

    fun sendServiceHealthEvent(
        context: Context,
        serviceName: String,
        eventType: String,
        details: Map<String, Any?> = emptyMap()
    ) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        if (!store.isTelemetryActive(remoteCfg)) return
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "ServiceHealth", eventType = eventType)
            put("service_name", serviceName)
            details.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload) { _, _ -> }
    }

    fun sendConfigSyncEvent(
        context: Context,
        ok: Boolean,
        trigger: String,
        previousVersion: String,
        newVersion: String,
        httpCode: Int?,
        latencyMs: Long,
        errorMsg: String?
    ) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = runCatching { store.cachedRemoteParserConfig() }.getOrNull()
        if (!store.isTelemetryActive(remoteCfg)) return
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(
                this,
                appCtx,
                store,
                source = "RemoteConfig",
                eventType = if (ok) "RemoteConfigSynced" else "RemoteConfigSyncFailed"
            )
            put("trigger", trigger)
            put("sync_ok", ok)
            put("prev_config_version", previousVersion)
            put("new_config_version", newVersion)
            put("http_code", httpCode ?: JSONObject.NULL)
            put("latency_ms", latencyMs)
            put("error", errorMsg ?: JSONObject.NULL)
        }
        dispatchPayload(appCtx, store, remoteCfg ?: ParserConfig.DEFAULT, webhookUrl, payload) { _, _ -> }
    }

    fun sendAnnouncementEvent(
        context: Context,
        eventType: String,
        announcement: AnnouncementConfig,
        surface: String,
        extraDetails: Map<String, Any?> = emptyMap()
    ) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        if (!store.isTelemetryActive(remoteCfg)) return
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "Announcement", eventType = eventType)
            put("announcement_id", announcement.id.ifBlank { "unnamed" })
            put("announcement_title", announcement.title)
            put("announcement_severity", announcement.severity)
            put("announcement_display_mode", announcement.displayMode)
            put("surface", surface)
            put("cta_url", announcement.ctaUrl.ifBlank { JSONObject.NULL })
            extraDetails.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload) { _, _ -> }
    }

    fun sendErrorEvent(
        context: Context,
        component: String,
        throwable: Throwable,
        details: Map<String, Any?> = emptyMap()
    ) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val stack = formatStackTrace(throwable, maxChars = 3500)
        store.appendDebugCapture(
            "Error/$component",
            appCtx.packageName,
            listOf("${throwable.javaClass.simpleName}: ${throwable.message ?: "no msg"}"),
            force = true
        )

        val remoteCfg = runCatching { store.cachedRemoteParserConfig() }.getOrNull() ?: ParserConfig.DEFAULT

        if (!store.isTelemetryActive(remoteCfg)) return
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) return

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "ErrorDiagnostic", eventType = "ErrorCaptured")
            put("component", component)
            put("exception_class", throwable.javaClass.name)
            put("exception_message", throwable.message ?: JSONObject.NULL)
            put("stack_trace", stack)
            details.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload) { _, _ -> }
    }

    fun enqueueCrashSynchronously(context: Context, thread: Thread, throwable: Throwable) {
        runCatching {
            val appCtx = context.applicationContext
            val store = ConfigStore(appCtx)
            val stack = formatStackTrace(throwable, maxChars = 4500)
            val rootCause = generateSequence(throwable) { it.cause }.last()

            store.appendDebugCapture(
                "CRASH/${thread.name}",
                appCtx.packageName,
                listOf("${throwable.javaClass.simpleName}: ${throwable.message}", stack.lineSequence().take(5).joinToString(" <- ")),
                force = true
            )

            val runtime = Runtime.getRuntime()
            val usedMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024))
            val maxMb = (runtime.maxMemory() / (1024 * 1024))

            val payload = JSONObject().apply {
                putCommonFields(this, appCtx, store, source = "CrashHandler", eventType = "AppCrash")
                put("thread_name", thread.name)
                put("is_main_thread", Looper.getMainLooper().thread === thread)
                put("exception_class", throwable.javaClass.name)
                put("exception_message", throwable.message ?: JSONObject.NULL)
                put("root_cause_class", rootCause.javaClass.name)
                put("root_cause_message", rootCause.message ?: JSONObject.NULL)
                put("memory_used_mb", usedMb)
                put("memory_max_mb", maxMb)
                put("stack_trace", stack)
                put("active_settings", JSONObject(store.settingsSnapshotMap()))
            }

            enqueuePendingPayload(appCtx, payload, maxQueueSize = 150, synchronousCommit = true)
        }
    }

    fun sendFeedbackMessage(
        context: Context,
        feedbackId: String,
        category: String,
        message: String,
        includeLogs: Boolean,
        onDone: (Boolean, String) -> Unit
    ) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        val webhookUrl = remoteCfg.feedbackChannel.webhookUrl
            .ifBlank { store.resolveEffectiveWebhookUrl(remoteCfg) }
        if (webhookUrl.isBlank()) {
            onDone(false, "No feedback endpoint configured")
            return
        }

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "BetaFeedback", eventType = "FeedbackMessage")
            put("feedback_id", feedbackId)
            put("feedback_category", category)
            put("feedback_message", message)
            put("included_logs", includeLogs)
            if (includeLogs) {
                put("last_decision_summary", redactPii(store.lastDecisionSummary))
                put("has_maps_destination", store.targetDestination.isNotBlank())
                put("maps_geocode_status", store.lastMapsGeocodeStatus.ifBlank { JSONObject.NULL })
                put("active_settings", JSONObject(store.settingsSnapshotMap()))
                put("local_debug_logs", redactPii(store.debugLogs.take(10_000)))
            }
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload, onDone)
    }

    fun sendDiagnosticsBundle(context: Context, trigger: String = "manual_button", onDone: (Boolean, String) -> Unit) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = RemoteConfigManager.getActiveConfig(appCtx)
        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) {
            onDone(false, "Log webhook URL is not set")
            return
        }

        val payload = JSONObject().apply {
            putCommonFields(this, appCtx, store, source = "Diagnostics", eventType = "FullDiagnosticsReport")
            put("trigger", trigger)
            put("pending_queue_before", pendingQueueCount(appCtx))
            put("total_logs_sent", store.totalLogsSentCount)
            put("last_decision_summary", redactPii(store.lastDecisionSummary))
            put("has_maps_destination", store.targetDestination.isNotBlank())
            put("maps_has_gps", store.targetLat != null && store.targetLng != null)
            put("maps_geocode_status", store.lastMapsGeocodeStatus.ifBlank { JSONObject.NULL })
            put("active_settings", JSONObject(store.settingsSnapshotMap()))
            put("local_debug_logs", redactPii(store.debugLogs.take(12_000)))
        }
        dispatchPayload(appCtx, store, remoteCfg, webhookUrl, payload, onDone)
    }

    fun flushQueueAsync(context: Context, onDone: ((Boolean, String) -> Unit)? = null) {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val remoteCfg = runCatching { store.cachedRemoteParserConfig() }.getOrNull() ?: ParserConfig.DEFAULT

        val webhookUrl = store.resolveEffectiveWebhookUrl(remoteCfg)
        if (webhookUrl.isBlank()) {
            onDone?.invoke(false, "Webhook URL blank")
            return
        }

        executor.execute {
            val result = drainPendingQueueBlocking(appCtx, store, webhookUrl)
            onDone?.invoke(result.first, result.second)
        }
    }

    fun buildShareableDiagnosticsText(context: Context): String {
        val appCtx = context.applicationContext
        val store = ConfigStore(appCtx)
        val stats = RideHistoryStore.computeStats(RideHistoryStore(appCtx).getAll(), RideHistoryStore.startOfTodayMs())
        return buildString {
            appendLine("=== Tafer Diagnostics ===")
            appendLine("App: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | Channel: ${BuildConfig.DISTRIBUTION_CHANNEL} | Config: v${store.activeConfigVersion}")
            appendLine("Install ID: ${store.installId}")
            appendLine("Vehicle: ${store.vehicleModelName.ifBlank { store.vehicleCategory }} (${store.vehicleFuelType})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT})")
            appendLine("Battery unrestricted: ${isIgnoringBatteryOpt(appCtx)} | Network: ${detectNetworkType(appCtx)}")
            appendLine("Maps geocode status: ${store.lastMapsGeocodeStatus.ifBlank { "-" }}")
            appendLine("Today stats: seen=${stats.seenCount}, shown=${stats.shownCount}, logged=${stats.acceptedCount}, net=${store.currencySymbol}${stats.totalNet}")
            appendLine("Telemetry: sent=${store.totalLogsSentCount}, queued=${pendingQueueCount(appCtx)}, last=${store.lastLogSyncStatus}")
            appendLine("Settings: ${store.settingsSnapshotMap()}")
            appendLine("--- Recent Captures (Redacted) ---")
            appendLine(redactPii(store.debugLogs))
        }
    }

    private fun putCommonFields(
        obj: JSONObject,
        context: Context,
        store: ConfigStore,
        source: String,
        eventType: String
    ) {
        obj.put("event_id", UUID.randomUUID().toString())
        obj.put("event_seq", store.nextLogSequence())
        obj.put("session_id", processSessionId)
        obj.put("install_id", store.installId)
        obj.put("source", source)
        obj.put("event_type", eventType)
        obj.put("app_version", BuildConfig.VERSION_NAME)
        obj.put("app_version_code", BuildConfig.VERSION_CODE)
        obj.put("build_type", BuildConfig.BUILD_TYPE)
        obj.put("config_version", store.activeConfigVersion)
        obj.put("app_language", store.appLanguage)
        obj.put("last_screen", store.lastActiveScreen)
        obj.put("android_sdk", Build.VERSION.SDK_INT)
        obj.put("android_release", Build.VERSION.RELEASE ?: "")
        obj.put("device_brand", Build.BRAND ?: "")
        obj.put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
        obj.put("is_emulator", isLikelyEmulator())
        obj.put("ui_night_mode", isDarkMode(context))
        obj.put("ignoring_battery_opt", isIgnoringBatteryOpt(context))
        obj.put("power_save_mode", isPowerSaveMode(context))
        obj.put("background_restricted", isBackgroundRestricted(context))
        obj.put("system_notifs_enabled", runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true))
        obj.put("post_notif_granted", isPostNotificationsGranted(context))
        obj.put("network_type", detectNetworkType(context))
        obj.put("ringer_mode", detectRingerMode(context))
        obj.put("distribution_channel", BuildConfig.DISTRIBUTION_CHANNEL)
        obj.put("vehicle_category", store.vehicleCategory)
        obj.put("vehicle_fuel", store.vehicleFuelType)
        obj.put("vehicle_model_id", store.vehicleModelId)
        obj.put("vehicle_model", store.vehicleModelName)
        obj.put("timezone", runCatching { ZoneId.systemDefault().id }.getOrDefault("UTC"))
        obj.put("device_locale", Locale.getDefault().toLanguageTag())
        obj.put("timestamp_iso", Instant.now().toString())
    }

    private fun dispatchPayload(
        context: Context,
        store: ConfigStore,
        remoteCfg: ParserConfig,
        url: String,
        payload: JSONObject,
        onDone: (Boolean, String) -> Unit
    ) {
        val src = payload.optString("source")
        val evt = payload.optString("event_type")
        val seq = payload.optLong("event_seq")
        Log.d(TAG, "POST #$seq [$src/$evt] -> ${payload.toString().take(320)}")

        executor.execute {
            if (detectNetworkType(context) == "offline") {
                enqueuePendingPayload(
                    context = context,
                    payload = payload,
                    maxQueueSize = remoteCfg.telemetry.maxOfflineQueueSize,
                    synchronousCommit = false
                )
                val qCount = pendingQueueCount(context)
                store.lastLogSyncStatus = "Queued ($qCount) · offline"
                onDone(false, "Offline (saved to offline queue: $qCount pending)")
                return@execute
            }

            // 1. First opportunistically flush any older offline-queued events in strict FIFO order
            drainPendingQueueBlocking(context, store, url)

            // 2. Now post the current event (with 1 fast retry on transient network glitch)
            val (ok, msg) = postSingleBlocking(url, payload)
            if (ok) {
                store.totalLogsSentCount += 1L
                store.lastLogSyncStatus = "OK ($msg)"
                onDone(true, msg)
            } else {
                enqueuePendingPayload(
                    context = context,
                    payload = payload,
                    maxQueueSize = remoteCfg.telemetry.maxOfflineQueueSize,
                    synchronousCommit = false
                )
                val qCount = pendingQueueCount(context)
                store.lastLogSyncStatus = "Queued ($qCount) · $msg"
                onDone(false, "$msg (saved to offline queue: $qCount pending)")
            }
        }
    }

    private fun drainPendingQueueBlocking(
        context: Context,
        store: ConfigStore,
        url: String
    ): Pair<Boolean, String> {
        if (detectNetworkType(context) == "offline") {
            return false to "Offline"
        }
        val snapshot: List<JSONObject> = synchronized(QUEUE_LOCK) {
            val prefs = context.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_PENDING_QUEUE, "[]") ?: "[]"
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return true to "Queue empty"
            if (arr.length() == 0) return true to "Queue empty"
            val list = mutableListOf<JSONObject>()
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { list.add(it) }
            }
            list
        }

        var sentNow = 0
        val remaining = mutableListOf<JSONObject>()
        var networkBlocked = false
        var lastErr = ""

        for (item in snapshot) {
            if (networkBlocked) {
                remaining.add(item)
                continue
            }
            val copy = JSONObject(item.toString()).apply {
                put("queued_retry", true)
                put("flushed_at_iso", Instant.now().toString())
            }
            val (ok, msg) = postSingleBlocking(url, copy)
            if (ok) {
                sentNow++
                store.totalLogsSentCount += 1L
                val fbId = item.optString("feedback_id", "")
                if (fbId.isNotBlank() && item.optString("event_type") == "FeedbackMessage") {
                    FeedbackStore(context).markDelivered(fbId)
                }
            } else {
                networkBlocked = true
                lastErr = msg
                remaining.add(item)
            }
        }

        synchronized(QUEUE_LOCK) {
            val prefs = context.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val outArr = JSONArray()
            remaining.forEach { outArr.put(it) }
            prefs.edit().putString(KEY_PENDING_QUEUE, outArr.toString()).apply()
        }

        return if (!networkBlocked) {
            if (sentNow > 0) store.lastLogSyncStatus = "Flushed $sentNow queued logs ✓"
            true to "Flushed $sentNow queued logs"
        } else {
            store.lastLogSyncStatus = "Queued (${remaining.size}) · $lastErr"
            false to "Flushed $sentNow, ${remaining.size} still queued ($lastErr)"
        }
    }

    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val LONG_DIGITS_REGEX = Regex("(?<!\\d)(?:\\+?\\d[\\s-]?){7,15}(?!\\d)")

    internal fun redactPii(text: String): String {
        if (text.isBlank()) return text
        return text
            .replace(EMAIL_REGEX, "[REDACTED_EMAIL]")
            .replace(LONG_DIGITS_REGEX, "[REDACTED_NUM]")
    }

    private fun postSingleBlocking(url: String, payload: JSONObject): Pair<Boolean, String> {
        if (!url.startsWith("https://")) {
            return false to "HTTPS required"
        }
        val bodyStr = payload.toString()
        var attempt = 0
        var lastError = "Network error"
        while (attempt < 2) {
            attempt++
            try {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Tafer-Android/${BuildConfig.VERSION_NAME}")
                    .post(bodyStr.toRequestBody(JSON_MEDIA))
                if (BuildConfig.DEFAULT_APP_API_KEY.isNotBlank()) {
                    reqBuilder.header("X-Tafer-Key", BuildConfig.DEFAULT_APP_API_KEY)
                }
                val req = reqBuilder.build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        return true to "HTTP ${resp.code}"
                    }
                    lastError = "HTTP ${resp.code}"
                    // Do not retry 4xx client errors (except 408/429)
                    if (resp.code in 400..499 && resp.code != 408 && resp.code != 429) {
                        Log.w(TAG, "POST non-retryable HTTP ${resp.code}")
                        return false to lastError
                    }
                }
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
            }
            if (attempt < 2) {
                runCatching { Thread.sleep(350L) }
            }
        }
        Log.w(TAG, "POST failed after retry: $lastError")
        return false to lastError
    }

    private fun enqueuePendingPayload(
        context: Context,
        payload: JSONObject,
        maxQueueSize: Int,
        synchronousCommit: Boolean
    ) {
        synchronized(QUEUE_LOCK) {
            val prefs = context.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_PENDING_QUEUE, "[]") ?: "[]"
            val existing = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
            val list = mutableListOf<JSONObject>()
            for (i in 0 until existing.length()) {
                existing.optJSONObject(i)?.let { list.add(it) }
            }
            list.add(payload)
            val trimmed = if (list.size > maxQueueSize) {
                list.takeLast(maxQueueSize)
            } else {
                list
            }
            val out = JSONArray()
            trimmed.forEach { out.put(it) }
            val editor = prefs.edit().putString(KEY_PENDING_QUEUE, out.toString())
            if (synchronousCommit) editor.commit() else editor.apply()
        }
    }

    private fun formatStackTrace(t: Throwable, maxChars: Int): String {
        return runCatching {
            val sw = StringWriter()
            val pw = PrintWriter(sw)
            t.printStackTrace(pw)
            pw.flush()
            sw.toString().take(maxChars)
        }.getOrDefault("${t.javaClass.name}: ${t.message}")
    }

    fun isIgnoringBatteryOpt(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(true)
    }

    private fun isPowerSaveMode(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return runCatching { pm.isPowerSaveMode }.getOrDefault(false)
    }

    private fun isBackgroundRestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        return runCatching { am.isBackgroundRestricted }.getOrDefault(false)
    }

    private fun isPostNotificationsGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun isDarkMode(context: Context): Boolean {
        val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mask == Configuration.UI_MODE_NIGHT_YES
    }

    private fun detectNetworkType(context: Context): String {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "unknown"
            val net = cm.activeNetwork ?: return "offline"
            val caps = cm.getNetworkCapabilities(net) ?: return "offline"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                else -> "other"
            }
        }.getOrDefault("unknown")
    }

    private fun detectRingerMode(context: Context): String {
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return "unknown"
            when (am.ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> "silent"
                AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
                AudioManager.RINGER_MODE_NORMAL -> "normal"
                else -> "unknown"
            }
        }.getOrDefault("unknown")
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
}
