package com.ridecopilot

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

data class PromoCodeRule(
    val code: String,
    val type: String, // "free_days" or "percent_off"
    val days: Int = 0,
    val percent: Int = 0,
    val label: String = ""
)

data class BillingConfig(
    val trialDays: Int = 7,
    val quarterlyPriceInr: Int = 179,
    val yearlyPriceInr: Int = 699,
    val currencySymbol: String = "₹",
    val checkoutProvider: String = "Dodo Payments",
    val paymentLinkQuarterly: String = "",
    val paymentLinkYearly: String = "",
    val promoCodes: Map<String, PromoCodeRule> = DEFAULT_PROMOS,
    val betaEnabled: Boolean = true,
    val blockedPhones: Set<String> = emptySet(),
    val validLicenseKeys: Set<String> = emptySet(),
    val killMessage: String = ""
) {
    companion object {
        val DEFAULT_PROMOS: Map<String, PromoCodeRule> = mapOf(
            "RAPIDO100" to PromoCodeRule("RAPIDO100", "free_days", days = 90, label = "Beta Tester — 90 days free"),
            "FREE30" to PromoCodeRule("FREE30", "free_days", days = 30, label = "30 days free access"),
            "LAUNCH50" to PromoCodeRule("LAUNCH50", "percent_off", percent = 50, label = "50% off subscription")
        )
        val DEFAULT = BillingConfig()
    }
}

data class AnnouncementLocalizedText(
    val title: String = "",
    val body: String = "",
    val ctaLabel: String = ""
)

data class AnnouncementConfig(
    val enabled: Boolean = false,
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val ctaLabel: String = "",
    val ctaUrl: String = "",
    val dismissible: Boolean = true,
    val severity: String = "info", // "info" | "success" | "warning" | "urgent"
    val displayMode: String = "both", // "banner" | "dialog" | "both"
    val systemNotification: Boolean = true,
    val minVersionCode: Int? = null,
    val maxVersionCode: Int? = null,
    val targetAliases: Set<String> = emptySet(),
    val targetPhones: Set<String> = emptySet(),
    val targetLanguages: Set<String> = emptySet(),
    val expiresAtIso: String = "",
    val translations: Map<String, AnnouncementLocalizedText> = emptyMap()
) {
    fun signature(): String = "$id|$title|$body|$ctaUrl|$severity|$displayMode"

    fun localizedTitle(lang: String): String =
        translations[lang.lowercase()]?.title?.takeIf { it.isNotBlank() } ?: title

    fun localizedBody(lang: String): String =
        translations[lang.lowercase()]?.body?.takeIf { it.isNotBlank() } ?: body

    fun localizedCtaLabel(lang: String): String =
        translations[lang.lowercase()]?.ctaLabel?.takeIf { it.isNotBlank() } ?: ctaLabel

    fun matchesTarget(
        versionCode: Int,
        alias: String,
        phone: String,
        lang: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!enabled || (body.isBlank() && translations.values.all { it.body.isBlank() })) return false
        if (minVersionCode != null && versionCode < minVersionCode) return false
        if (maxVersionCode != null && versionCode > maxVersionCode) return false
        if (expiresAtIso.isNotBlank()) {
            val expMs = runCatching { Instant.parse(expiresAtIso).toEpochMilli() }.getOrNull()
            if (expMs != null && nowMs > expMs) return false
        }
        if (targetLanguages.isNotEmpty() && lang.lowercase() !in targetLanguages) return false
        if (targetAliases.isNotEmpty()) {
            val cleanAlias = alias.trim().lowercase()
            if (cleanAlias.isEmpty() || cleanAlias !in targetAliases) return false
        }
        if (targetPhones.isNotEmpty()) {
            if (!BillingManager.isPhoneBlocked(phone, targetPhones)) return false
        }
        return true
    }
}

data class TelemetryConfig(
    val enabled: Boolean = true,
    val logWebhookUrl: String = "",
    val captureRawUnparsed: Boolean = true,
    val forceDebugLogs: Boolean = false,
    val heartbeatIntervalSec: Int = 300,
    val offerDedupeSec: Int = 8,
    val unparsedDedupeSec: Int = 10,
    val mapsDedupeSec: Int = 20,
    val maxOfflineQueueSize: Int = 150
)

data class RemoteDefaultSettings(
    val currencySymbol: String? = null,
    val fuelCostPerKm: Double? = null,
    val commissionPercent: Double? = null,
    val minNetPerKm: Double? = null,
    val minNetPerHour: Double? = null,
    val maxDetourKm: Double? = null,
    val maxPickupKm: Double? = null,
    val maxTripKm: Double? = null,
    val maxDurationMin: Int? = null,
    val maxExtraTargetMin: Int? = null,
    val deliveryCommissionPercent: Double? = null,
    val deliveryMinNetPerKm: Double? = null,
    val deliveryMinNetPerHour: Double? = null,
    val deliveryMaxPickupKm: Double? = null,
    val deliveryMaxTripKm: Double? = null,
    val deliveryAvgWaitMin: Int? = null
)

data class AppTuningConfig(
    val configRefreshIntervalSec: Int = 300,
    val foregroundRefreshIntervalSec: Int = 60,
    val overlayDisplayDurationMs: Long = 12_000L,
    val mapsScanIntervalMs: Long = 600L,
    val maybePayRatio: Double = 0.72,
    val maybeHourlyRatio: Double = 0.75,
    val maybeDetourMultiplier: Double = 1.8,
    val tomtomDeclineMultiplier: Double = 1.4,
    val bottomOverlayPlatforms: Set<String> = setOf("rapido", "shadowfax"),
    val ocrFallbackEnabled: Boolean = true,
    val remoteDefaults: RemoteDefaultSettings = RemoteDefaultSettings()
)

data class AppUpdateConfig(
    val enabled: Boolean = false,
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val apkUrl: String = "",
    val releaseNotes: String = "",
    val releaseNotesI18n: Map<String, String> = emptyMap(),
    val forceUpdate: Boolean = false,
    val sha256: String = ""
) {
    fun isUpdateAvailable(currentVersionCode: Int): Boolean =
        enabled && apkUrl.isNotBlank() && latestVersionCode > currentVersionCode

    fun localizedReleaseNotes(lang: String): String =
        releaseNotesI18n[AppStrings.normalizeLang(lang)]?.takeIf { it.isNotBlank() } ?: releaseNotes

    fun signature(): String = "$latestVersionCode|$latestVersionName|$apkUrl|$forceUpdate"
}

data class FeedbackReply(
    val id: String,
    val author: String = "Tafer Team",
    val message: String = "",
    val messageI18n: Map<String, String> = emptyMap(),
    val timestampIso: String = "",
    val targetInstallId: String = "",
    val targetAlias: String = "",
    val targetPhone: String = ""
) {
    fun localizedMessage(lang: String): String =
        messageI18n[AppStrings.normalizeLang(lang)]?.takeIf { it.isNotBlank() } ?: message

    fun matchesTester(installId: String, alias: String, phone: String): Boolean {
        if (message.isBlank() && messageI18n.values.all { it.isBlank() }) return false
        if (targetInstallId.isNotBlank() && !targetInstallId.equals(installId, ignoreCase = true)) {
            return false
        }
        if (targetAlias.isNotBlank() && !targetAlias.equals(alias.trim(), ignoreCase = true)) {
            return false
        }
        if (targetPhone.isNotBlank() && !BillingManager.isPhoneBlocked(phone, setOf(targetPhone))) {
            return false
        }
        return true
    }
}

data class FeedbackChannelConfig(
    val enabled: Boolean = true,
    val title: String = "",
    val subtitle: String = "",
    val webhookUrl: String = "",
    val whatsappPhone: String = "",
    val whatsappPrefill: String = "",
    val supportEmail: String = "",
    val replies: List<FeedbackReply> = emptyList()
) {
    fun localizedTitle(lang: String): String {
        val norm = AppStrings.normalizeLang(lang)
        return if (norm == "en" && title.isNotBlank()) title else AppStrings.feedbackTitle(norm)
    }

    fun localizedSubtitle(lang: String): String {
        val norm = AppStrings.normalizeLang(lang)
        return if (norm == "en" && subtitle.isNotBlank()) subtitle else AppStrings.feedbackSubtitle(norm)
    }

    fun buildWhatsAppUrl(lang: String, driverName: String = "", versionName: String = ""): String {
        val digits = whatsappPhone.filter { it.isDigit() }
        if (digits.length < 7) return ""
        val baseMsg = whatsappPrefill.ifBlank { "Hi, I'm testing Tafer Beta:" }
        val meta = listOfNotNull(
            driverName.trim().takeIf { it.isNotEmpty() },
            versionName.trim().takeIf { it.isNotEmpty() }?.let { "v$it" }
        ).joinToString(" · ")
        val fullMsg = if (meta.isNotEmpty()) "$baseMsg ($meta) " else "$baseMsg "
        val encoded = java.net.URLEncoder.encode(fullMsg, java.nio.charset.StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        return "https://wa.me/$digits?text=$encoded"
    }

    fun repliesFor(installId: String, alias: String, phone: String): List<FeedbackReply> =
        replies.filter { it.matchesTester(installId, alias, phone) }
}

data class ParserConfig(
    val configVersion: String,
    val driverPackages: Set<String>,
    val offerTriggerWords: List<String>,
    val ignoreUiLabels: List<String>,
    val prefixFareRegex: Regex,
    val suffixFareRegex: Regex,
    val distanceRegex: Regex,
    val billing: BillingConfig = BillingConfig.DEFAULT,
    val tomtomEnabled: Boolean = true,
    val tomtomApiKey: String = BuildConfig.DEFAULT_TOMTOM_API_KEY,
    val announcement: AnnouncementConfig = AnnouncementConfig(),
    val announcements: List<AnnouncementConfig> = emptyList(),
    val platformNames: Map<String, String> = DEFAULT_PLATFORM_NAMES,
    val telemetry: TelemetryConfig = TelemetryConfig(),
    val tuning: AppTuningConfig = AppTuningConfig(),
    val appUpdate: AppUpdateConfig = AppUpdateConfig(),
    val feedbackChannel: FeedbackChannelConfig = FeedbackChannelConfig(),
    val deliveryPackages: Set<String> = DEFAULT_DELIVERY_PACKAGES
) {
    fun isDeliveryPackage(packageName: String): Boolean {
        if (packageName in deliveryPackages) return true
        val lower = packageName.lowercase()
        return deliveryPackages.any { it.equals(lower, ignoreCase = true) }
    }
    fun allConfiguredAnnouncements(): List<AnnouncementConfig> {
        val combined = buildList {
            addAll(announcements)
            if (announcement.enabled || announcement.id.isNotBlank() || announcement.body.isNotBlank()) {
                add(announcement)
            }
        }
        return combined.distinctBy { it.signature() }
    }

    fun activeAnnouncementsFor(
        versionCode: Int,
        alias: String,
        phone: String,
        lang: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<AnnouncementConfig> =
        allConfiguredAnnouncements().filter {
            it.matchesTarget(versionCode, alias, phone, lang, nowMs)
        }

    fun resolvePlatformName(packageName: String): String {
        platformNames[packageName]?.takeIf { it.isNotBlank() }?.let { return it }
        val lower = packageName.lowercase()
        for ((pkgKey, label) in platformNames) {
            if (lower == pkgKey.lowercase() && label.isNotBlank()) return label
        }
        return platformName(packageName)
    }

    companion object {
        const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

        val DEFAULT_DELIVERY_PACKAGES: Set<String> = setOf(
            "in.swiggy.deliveryapp",
            "com.zomato.delivery",
            "com.shadowfax.partner",
            "com.loadshare.deliveryapp",
            "com.blinkit.delivery",
            "com.zepto.rider",
            "in.porter.partner",
            "com.eatclub.delivery"
        )

        val DEFAULT_PLATFORM_NAMES: Map<String, String> = mapOf(
            "com.ubercab.driver" to "Uber",
            "com.rapido.captain" to "Rapido",
            "com.rapido.rider" to "Rapido",
            "com.olacabs.driver" to "Ola",
            "com.grabtaxi.driver2" to "Grab",
            "sinet.startup.inDriver" to "inDrive",
            "in.juspay.nammayatri.partner" to "Namma Yatri",
            "in.swiggy.deliveryapp" to "Swiggy",
            "com.zomato.delivery" to "Zomato",
            "com.shadowfax.partner" to "Shadowfax",
            "com.loadshare.deliveryapp" to "LoadShare",
            "com.blinkit.delivery" to "Blinkit",
            "com.zepto.rider" to "Zepto",
            "in.porter.partner" to "Porter",
            "com.eatclub.delivery" to "EatClub"
        )

        private const val DEFAULT_PREFIX_FARE =
            """(?i)(₹|rs\.?|inr|rm|s\$|sgd|thb|฿|php|₱|rp|idr|\$|€|£)\s*(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:[.,]\d{1,3})?)"""
        private const val DEFAULT_SUFFIX_FARE =
            """(?i)(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:[.,]\d{1,3})?)\s*(₹|inr|฿|₫|vnd|đ|rm|€|£)"""
        private const val DEFAULT_DISTANCE =
            """(?i)(\d+(?:[.,]\d+)?)\s*(kms?|m)\b"""

        val DEFAULT = ParserConfig(
            configVersion = "built-in-2.4.0",
            driverPackages = DEFAULT_PLATFORM_NAMES.keys,
            offerTriggerWords = listOf(
                "accept", "accepter", "decline", "refuser", "pickup", "pick-up",
                "drop", "drop-off", "dropoff", "away", "ride", "trip", "request", "new order",
                "captain", "grabcar", "grabbike", "justgrab", "cash", "upi", "wallet",
                "confirm", "exclusive", "cash payment", "bike saver", "bike boost", "moto", "uber go",
                "expected earnings", "estimated earning", "2 pickup", "orders near you",
                "choose order", "accept order", "prepaid", "high wait time", "instamart",
                "pickup food", "delivery", "parcel", "deny", "reject"
            ),
            ignoreUiLabels = listOf(
                "accept", "accepter", "decline", "refuser", "min", "away",
                "uber", "rapido", "ola", "grab", "grabcar", "grabbike", "justgrab",
                "cash", "upi", "wallet", "online", "rating",
                "bike boost", "bike", "auto", "cab", "parcel", "delivery",
                "(cash)", "(upi)", "(online)",
                "confirm", "exclusive", "cash payment", "online payment",
                "bike saver", "uber go", "moto",
                "pickup", "pick-up", "drop", "drop-off", "dropoff",
                "new order", "new order!", "expected earnings", "estimated earning",
                "2 pickup earnings", "2 pickup details", "pickup food", "pickup order",
                "accept order", "choose order", "orders near you", "prepaid", "cod",
                "high wait time", "includes", "surge", "instamart order", "deny", "reject", "help"
            ),
            prefixFareRegex = Regex(DEFAULT_PREFIX_FARE),
            suffixFareRegex = Regex(DEFAULT_SUFFIX_FARE),
            distanceRegex = Regex(DEFAULT_DISTANCE),
            deliveryPackages = DEFAULT_DELIVERY_PACKAGES
        )

        fun fromJson(jsonStr: String): ParserConfig? {
            return runCatching {
                val obj = JSONObject(jsonStr)
                val version = obj.optString("config_version", "remote").trim().ifEmpty { "remote" }
                val packages = obj.optJSONArray("driver_packages")?.toStringList()?.toSet()
                    ?.takeIf { it.isNotEmpty() } ?: DEFAULT.driverPackages
                val deliveryPkgs = obj.optJSONArray("delivery_packages")?.toStringList()?.toSet()
                    ?.takeIf { it.isNotEmpty() } ?: DEFAULT_DELIVERY_PACKAGES

                val mergeTriggers = obj.optBoolean("merge_default_triggers", false)
                val remoteTriggers = obj.optJSONArray("offer_trigger_words")?.toStringList()
                    ?.map { it.lowercase() }?.distinct()
                val triggers = when {
                    remoteTriggers == null || remoteTriggers.isEmpty() -> DEFAULT.offerTriggerWords
                    mergeTriggers -> (DEFAULT.offerTriggerWords + remoteTriggers).distinct()
                    else -> remoteTriggers
                }

                val mergeIgnores = obj.optBoolean("merge_default_ignores", false)
                val remoteIgnores = obj.optJSONArray("ignore_ui_labels")?.toStringList()
                    ?.map { it.lowercase() }?.distinct()
                val ignores = when {
                    remoteIgnores == null || remoteIgnores.isEmpty() -> DEFAULT.ignoreUiLabels
                    mergeIgnores -> (DEFAULT.ignoreUiLabels + remoteIgnores).distinct()
                    else -> remoteIgnores
                }

                val platformMap = LinkedHashMap<String, String>(DEFAULT_PLATFORM_NAMES)
                obj.optJSONObject("platform_names")?.let { pObj ->
                    val keys = pObj.keys()
                    while (keys.hasNext()) {
                        val pkg = keys.next().trim()
                        val label = pObj.optString(pkg, "").trim()
                        if (pkg.isNotEmpty() && label.isNotEmpty()) {
                            platformMap[pkg] = label
                        }
                    }
                }

                val prefixRegex = obj.optString("prefix_fare_regex", "")
                    .takeIf { it.isNotBlank() }
                    ?.let { runCatching { Regex(it) }.getOrNull() }
                    ?: DEFAULT.prefixFareRegex

                val suffixRegex = obj.optString("suffix_fare_regex", "")
                    .takeIf { it.isNotBlank() }
                    ?.let { runCatching { Regex(it) }.getOrNull() }
                    ?: DEFAULT.suffixFareRegex

                val distRegex = obj.optString("distance_regex", "")
                    .takeIf { it.isNotBlank() }
                    ?.let { runCatching { Regex(it) }.getOrNull() }
                    ?: DEFAULT.distanceRegex

                val billingObj = obj.optJSONObject("billing")
                val billing = if (billingObj != null) {
                    val promosObj = billingObj.optJSONObject("promo_codes")
                    val resolvedPromos: Map<String, PromoCodeRule> = if (promosObj != null) {
                        val promos = mutableMapOf<String, PromoCodeRule>()
                        val keys = promosObj.keys()
                        while (keys.hasNext()) {
                            val rawKey = keys.next()
                            val key = rawKey.trim().uppercase()
                            val pObj = promosObj.optJSONObject(rawKey) ?: continue
                            val type = pObj.optString("type", "percent_off")
                            val days = pObj.optInt("days", 0)
                            val pct = pObj.optInt("percent", 0)
                            val label = pObj.optString("label", "")
                            if (key.isNotEmpty()) {
                                promos[key] = PromoCodeRule(key, type, days, pct, label)
                            }
                        }
                        promos
                    } else {
                        BillingConfig.DEFAULT_PROMOS
                    }

                    val blockedSet = billingObj.optJSONArray("blocked_phones")?.toStringList()?.toSet() ?: emptySet()
                    val validKeysSet = billingObj.optJSONArray("valid_license_keys")?.toStringList()
                        ?.map { it.uppercase() }?.toSet() ?: emptySet()

                    BillingConfig(
                        trialDays = billingObj.optInt("trial_days", BillingConfig.DEFAULT.trialDays).coerceAtLeast(0),
                        quarterlyPriceInr = billingObj.optInt("quarterly_price_inr", BillingConfig.DEFAULT.quarterlyPriceInr).coerceAtLeast(1),
                        yearlyPriceInr = billingObj.optInt("yearly_price_inr", BillingConfig.DEFAULT.yearlyPriceInr).coerceAtLeast(1),
                        currencySymbol = billingObj.optString("currency_symbol", "₹").trim().ifEmpty { "₹" },
                        checkoutProvider = billingObj.optString("checkout_provider", "Dodo Payments").trim().ifEmpty { "Dodo Payments" },
                        paymentLinkQuarterly = billingObj.optString("payment_link_quarterly", "").trim(),
                        paymentLinkYearly = billingObj.optString("payment_link_yearly", "").trim(),
                        promoCodes = resolvedPromos,
                        betaEnabled = billingObj.optBoolean("beta_enabled", true),
                        blockedPhones = blockedSet,
                        validLicenseKeys = validKeysSet,
                        killMessage = billingObj.optString("kill_message", "").trim()
                    )
                } else {
                    BillingConfig.DEFAULT
                }

                val singleAnnouncement = obj.optJSONObject("announcement")
                    ?.let { parseAnnouncementObject(it, defaultEnabled = false) }
                    ?: AnnouncementConfig()

                val listAnnouncements = buildList {
                    val arr = obj.optJSONArray("announcements")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val itemObj = arr.optJSONObject(i) ?: continue
                            add(parseAnnouncementObject(itemObj, defaultEnabled = true))
                        }
                    }
                }

                val telemetryObj = obj.optJSONObject("telemetry")
                val telemetry = if (telemetryObj != null) {
                    TelemetryConfig(
                        enabled = telemetryObj.optBoolean("enabled", true),
                        logWebhookUrl = telemetryObj.optString("log_webhook_url", "").trim(),
                        captureRawUnparsed = telemetryObj.optBoolean("capture_raw_unparsed", true),
                        forceDebugLogs = telemetryObj.optBoolean("force_debug_logs", false),
                        heartbeatIntervalSec = telemetryObj.optInt("heartbeat_interval_sec", 300).coerceIn(30, 3600),
                        offerDedupeSec = telemetryObj.optInt("offer_dedupe_sec", 8).coerceIn(2, 120),
                        unparsedDedupeSec = telemetryObj.optInt("unparsed_dedupe_sec", 10).coerceIn(3, 120),
                        mapsDedupeSec = telemetryObj.optInt("maps_dedupe_sec", 20).coerceIn(5, 300),
                        maxOfflineQueueSize = telemetryObj.optInt("max_offline_queue_size", 150).coerceIn(20, 500)
                    )
                } else {
                    TelemetryConfig()
                }

                val tuningObj = obj.optJSONObject("app_tuning")
                val tuning = if (tuningObj != null) {
                    val defObj = tuningObj.optJSONObject("default_settings")
                    val remoteDefaults = if (defObj != null) {
                        RemoteDefaultSettings(
                            currencySymbol = defObj.optString("currency_symbol", "").trim().takeIf { it.isNotEmpty() },
                            fuelCostPerKm = defObj.optDoubleOrNull("fuel_cost_per_km"),
                            commissionPercent = defObj.optDoubleOrNull("commission_pct"),
                            minNetPerKm = defObj.optDoubleOrNull("min_net_per_km"),
                            minNetPerHour = defObj.optDoubleOrNull("min_net_per_hour"),
                            maxDetourKm = defObj.optDoubleOrNull("max_detour_km"),
                            maxPickupKm = defObj.optDoubleOrNull("max_pickup_km"),
                            maxTripKm = defObj.optDoubleOrNull("max_trip_km"),
                            maxDurationMin = defObj.optIntOrNull("max_duration_min"),
                            maxExtraTargetMin = defObj.optIntOrNull("max_extra_target_min"),
                            deliveryCommissionPercent = defObj.optDoubleOrNull("delivery_commission_pct"),
                            deliveryMinNetPerKm = defObj.optDoubleOrNull("delivery_min_net_per_km"),
                            deliveryMinNetPerHour = defObj.optDoubleOrNull("delivery_min_net_per_hour"),
                            deliveryMaxPickupKm = defObj.optDoubleOrNull("delivery_max_pickup_km"),
                            deliveryMaxTripKm = defObj.optDoubleOrNull("delivery_max_trip_km"),
                            deliveryAvgWaitMin = defObj.optIntOrNull("delivery_avg_wait_min")
                        )
                    } else {
                        RemoteDefaultSettings()
                    }
                    val bottomPlats = tuningObj.optJSONArray("bottom_overlay_platforms")
                        ?.toStringList()?.map { it.lowercase() }?.toSet()
                        ?: setOf("rapido", "shadowfax")
                    AppTuningConfig(
                        configRefreshIntervalSec = tuningObj.optInt("config_refresh_interval_sec", 300).coerceIn(30, 7200),
                        foregroundRefreshIntervalSec = tuningObj.optInt("foreground_refresh_interval_sec", 60).coerceIn(15, 3600),
                        overlayDisplayDurationMs = tuningObj.optLong("overlay_display_duration_ms", 12_000L).coerceIn(4_000L, 45_000L),
                        mapsScanIntervalMs = tuningObj.optLong("maps_scan_interval_ms", 600L).coerceIn(250L, 5_000L),
                        maybePayRatio = tuningObj.optDouble("maybe_pay_ratio", 0.72).coerceIn(0.3, 0.99),
                        maybeHourlyRatio = tuningObj.optDouble("maybe_hourly_ratio", 0.75).coerceIn(0.3, 0.99),
                        maybeDetourMultiplier = tuningObj.optDouble("maybe_detour_multiplier", 1.8).coerceIn(1.05, 4.0),
                        tomtomDeclineMultiplier = tuningObj.optDouble("tomtom_decline_multiplier", 1.4).coerceIn(1.05, 4.0),
                        bottomOverlayPlatforms = bottomPlats,
                        ocrFallbackEnabled = tuningObj.optBoolean("ocr_fallback_enabled", true),
                        remoteDefaults = remoteDefaults
                    )
                } else {
                    AppTuningConfig()
                }

                val tomtomEnabled = obj.optBoolean("tomtom_enabled", true)
                val rawTomTomKey = obj.optString("tomtom_api_key", "").trim()
                val resolvedTomTomKey = when {
                    !tomtomEnabled -> ""
                    rawTomTomKey.isNotBlank() -> rawTomTomKey
                    else -> DEFAULT.tomtomApiKey
                }

                val updateObj = obj.optJSONObject("app_update")
                val appUpdate = if (updateObj != null) {
                    val notesI18n = mutableMapOf<String, String>()
                    updateObj.optJSONObject("release_notes_i18n")?.let { nObj ->
                        val keys = nObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next().trim().lowercase()
                            val v = nObj.optString(k, "").trim()
                            if (k.isNotEmpty() && v.isNotEmpty()) notesI18n[k] = v
                        }
                    }
                    for (lang in listOf("en", "hi", "bn", "mr", "te", "ta", "kn", "ml", "gu", "pa")) {
                        val v = updateObj.optString("release_notes_$lang", "").trim()
                        if (v.isNotEmpty()) notesI18n[lang] = v
                    }
                    AppUpdateConfig(
                        enabled = updateObj.optBoolean("enabled", false),
                        latestVersionCode = updateObj.optInt("latest_version_code", 0),
                        latestVersionName = updateObj.optString("latest_version_name", "").trim(),
                        apkUrl = updateObj.optString("apk_url", "").trim(),
                        releaseNotes = updateObj.optString("release_notes", "").trim(),
                        releaseNotesI18n = notesI18n,
                        forceUpdate = updateObj.optBoolean("force_update", false),
                        sha256 = updateObj.optString("sha256", "").trim().lowercase()
                    )
                } else {
                    AppUpdateConfig()
                }

                val fbObj = obj.optJSONObject("feedback_channel")
                val feedbackChannel = if (fbObj != null) {
                    val replyList = buildList {
                        val arr = fbObj.optJSONArray("replies")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val rObj = arr.optJSONObject(i) ?: continue
                                val rId = rObj.optString("id", "reply_$i").trim().ifEmpty { "reply_$i" }
                                val msgI18n = mutableMapOf<String, String>()
                                rObj.optJSONObject("message_i18n")?.let { mObj ->
                                    val keys = mObj.keys()
                                    while (keys.hasNext()) {
                                        val k = keys.next().trim().lowercase()
                                        val v = mObj.optString(k, "").trim()
                                        if (k.isNotEmpty() && v.isNotEmpty()) msgI18n[k] = v
                                    }
                                }
                                for (lang in listOf("en", "hi", "bn", "mr", "te", "ta", "kn", "ml", "gu", "pa")) {
                                    val v = rObj.optString("message_$lang", "").trim()
                                    if (v.isNotEmpty()) msgI18n[lang] = v
                                }
                                add(
                                    FeedbackReply(
                                        id = rId,
                                        author = rObj.optString("author", "Tafer Team").trim().ifEmpty { "Tafer Team" },
                                        message = rObj.optString("message", "").trim(),
                                        messageI18n = msgI18n,
                                        timestampIso = rObj.optString("timestamp_iso", "").trim(),
                                        targetInstallId = rObj.optString("target_install_id", "").trim(),
                                        targetAlias = rObj.optString("target_alias", "").trim(),
                                        targetPhone = rObj.optString("target_phone", "").trim()
                                    )
                                )
                            }
                        }
                    }
                    FeedbackChannelConfig(
                        enabled = fbObj.optBoolean("enabled", true),
                        title = fbObj.optString("title", "").trim(),
                        subtitle = fbObj.optString("subtitle", "").trim(),
                        webhookUrl = fbObj.optString("webhook_url", "").trim(),
                        whatsappPhone = fbObj.optString("whatsapp_phone", "").trim(),
                        whatsappPrefill = fbObj.optString("whatsapp_prefill", "").trim(),
                        supportEmail = fbObj.optString("support_email", "").trim(),
                        replies = replyList
                    )
                } else {
                    FeedbackChannelConfig()
                }

                ParserConfig(
                    configVersion = version,
                    driverPackages = packages,
                    offerTriggerWords = triggers,
                    ignoreUiLabels = ignores,
                    prefixFareRegex = prefixRegex,
                    suffixFareRegex = suffixRegex,
                    distanceRegex = distRegex,
                    billing = billing,
                    tomtomEnabled = tomtomEnabled,
                    tomtomApiKey = resolvedTomTomKey,
                    announcement = singleAnnouncement,
                    announcements = listAnnouncements,
                    platformNames = platformMap,
                    telemetry = telemetry,
                    tuning = tuning,
                    appUpdate = appUpdate,
                    feedbackChannel = feedbackChannel,
                    deliveryPackages = deliveryPkgs
                )
            }.getOrNull()
        }

        private fun parseAnnouncementObject(annObj: JSONObject, defaultEnabled: Boolean): AnnouncementConfig {
            val translations = mutableMapOf<String, AnnouncementLocalizedText>()
            annObj.optJSONObject("i18n")?.let { i18nObj ->
                val langs = i18nObj.keys()
                while (langs.hasNext()) {
                    val langKey = langs.next().trim().lowercase()
                    val tObj = i18nObj.optJSONObject(langKey) ?: continue
                    translations[langKey] = AnnouncementLocalizedText(
                        title = tObj.optString("title", "").trim(),
                        body = tObj.optString("body", "").trim(),
                        ctaLabel = tObj.optString("cta_label", "").trim()
                    )
                }
            }
            for (lang in listOf("en", "hi", "bn", "mr", "te", "ta", "kn", "ml", "gu", "pa")) {
                val tTitle = annObj.optString("title_$lang", "").trim()
                val tBody = annObj.optString("body_$lang", "").trim()
                val tCta = annObj.optString("cta_label_$lang", "").trim()
                if (tTitle.isNotEmpty() || tBody.isNotEmpty() || tCta.isNotEmpty()) {
                    val existing = translations[lang]
                    translations[lang] = AnnouncementLocalizedText(
                        title = tTitle.ifEmpty { existing?.title.orEmpty() },
                        body = tBody.ifEmpty { existing?.body.orEmpty() },
                        ctaLabel = tCta.ifEmpty { existing?.ctaLabel.orEmpty() }
                    )
                }
            }
            return AnnouncementConfig(
                enabled = annObj.optBoolean("enabled", defaultEnabled),
                id = annObj.optString("id", "").trim(),
                title = annObj.optString("title", "").trim(),
                body = annObj.optString("body", "").trim(),
                ctaLabel = annObj.optString("cta_label", "").trim(),
                ctaUrl = annObj.optString("cta_url", "").trim(),
                dismissible = annObj.optBoolean("dismissible", true),
                severity = annObj.optString("severity", "info").trim().lowercase().ifEmpty { "info" },
                displayMode = annObj.optString("display_mode", "both").trim().lowercase().ifEmpty { "both" },
                systemNotification = annObj.optBoolean("system_notification", true),
                minVersionCode = annObj.optIntOrNull("min_version_code"),
                maxVersionCode = annObj.optIntOrNull("max_version_code"),
                targetAliases = annObj.optJSONArray("target_aliases")?.toStringList()
                    ?.map { it.lowercase() }?.toSet() ?: emptySet(),
                targetPhones = annObj.optJSONArray("target_phones")?.toStringList()?.toSet() ?: emptySet(),
                targetLanguages = annObj.optJSONArray("target_languages")?.toStringList()
                    ?.map { it.lowercase() }?.toSet() ?: emptySet(),
                expiresAtIso = annObj.optString("expires_at_iso", "").trim(),
                translations = translations
            )
        }

        fun platformName(packageName: String): String {
            DEFAULT_PLATFORM_NAMES[packageName]?.let { return it }
            return when {
                packageName.contains("uber", ignoreCase = true) -> "Uber"
                packageName.contains("rapido", ignoreCase = true) -> "Rapido"
                packageName.contains("grab", ignoreCase = true) -> "Grab"
                packageName.contains("ola", ignoreCase = true) -> "Ola"
                packageName.contains("indriver", ignoreCase = true) -> "inDrive"
                packageName.contains("nammayatri", ignoreCase = true) -> "Namma Yatri"
                packageName.contains("bolt", ignoreCase = true) -> "Bolt"
                packageName.contains("heetch", ignoreCase = true) -> "Heetch"
                packageName.contains("porter", ignoreCase = true) -> "Porter"
                packageName.contains("swiggy", ignoreCase = true) -> "Swiggy"
                packageName.contains("zomato", ignoreCase = true) -> "Zomato"
                packageName.contains("shadowfax", ignoreCase = true) -> "Shadowfax"
                packageName.contains("loadshare", ignoreCase = true) -> "LoadShare"
                packageName.contains("blinkit", ignoreCase = true) -> "Blinkit"
                packageName.contains("zepto", ignoreCase = true) -> "Zepto"
                packageName.contains("eatclub", ignoreCase = true) -> "EatClub"
                else -> packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }.ifBlank { "Ride" }
            }
        }

        private fun JSONObject.optDoubleOrNull(key: String): Double? =
            if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null

        private fun JSONObject.optIntOrNull(key: String): Int? =
            if (has(key) && !isNull(key)) optInt(key) else null

        private fun JSONArray.toStringList(): List<String> {
            val out = mutableListOf<String>()
            for (i in 0 until length()) {
                val item = optString(i, "").trim()
                if (item.isNotEmpty()) out.add(item)
            }
            return out
        }
    }
}
