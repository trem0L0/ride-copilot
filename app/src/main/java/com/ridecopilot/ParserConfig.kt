package com.ridecopilot

import org.json.JSONArray
import org.json.JSONObject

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

data class AnnouncementConfig(
    val enabled: Boolean = false,
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val ctaLabel: String = "",
    val ctaUrl: String = "",
    val dismissible: Boolean = true
)

data class ParserConfig(
    val configVersion: String,
    val driverPackages: Set<String>,
    val offerTriggerWords: List<String>,
    val ignoreUiLabels: List<String>,
    val prefixFareRegex: Regex,
    val suffixFareRegex: Regex,
    val distanceRegex: Regex,
    val billing: BillingConfig = BillingConfig.DEFAULT,
    val tomtomApiKey: String = "vwgBVs1W4aTUIEg5MhpkzcHYdMh4X4E9",
    val announcement: AnnouncementConfig = AnnouncementConfig()
) {
    companion object {
        const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

        private const val DEFAULT_PREFIX_FARE =
            """(?i)(₹|rs\.?|inr|rm|s\$|sgd|thb|฿|php|₱|rp|idr|\$|€)\s*(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:[.,]\d{1,3})?)"""
        private const val DEFAULT_SUFFIX_FARE =
            """(?i)(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:[.,]\d{1,3})?)\s*(₹|inr|฿|₫|vnd|đ|rm|€)"""
        private const val DEFAULT_DISTANCE =
            """(?i)(\d+(?:[.,]\d+)?)\s*(kms?|m)\b"""

        val DEFAULT = ParserConfig(
            configVersion = "built-in-2.3.0",
            driverPackages = setOf(
                "com.ubercab.driver",
                "com.rapido.captain",
                "com.rapido.rider",
                "com.olacabs.driver",
                "com.grabtaxi.driver2",
                "sinet.startup.inDriver",
                "in.juspay.nammayatri.partner"
            ),
            offerTriggerWords = listOf(
                "accept", "accepter", "decline", "refuser", "pickup", "pick-up",
                "drop", "drop-off", "dropoff", "away", "ride", "trip", "request", "new order",
                "captain", "grabcar", "grabbike", "justgrab", "cash", "upi", "wallet",
                "confirm", "exclusive", "cash payment", "bike saver", "bike boost", "moto", "uber go"
            ),
            ignoreUiLabels = listOf(
                "accept", "accepter", "decline", "refuser", "min", "away",
                "uber", "rapido", "ola", "grab", "grabcar", "grabbike", "justgrab",
                "cash", "upi", "wallet", "online", "rating",
                "bike boost", "bike", "auto", "cab", "parcel", "delivery",
                "(cash)", "(upi)", "(online)",
                "confirm", "exclusive", "cash payment", "online payment",
                "bike saver", "uber go", "moto",
                "pickup", "pick-up", "drop", "drop-off", "dropoff"
            ),
            prefixFareRegex = Regex(DEFAULT_PREFIX_FARE),
            suffixFareRegex = Regex(DEFAULT_SUFFIX_FARE),
            distanceRegex = Regex(DEFAULT_DISTANCE)
        )

        fun fromJson(jsonStr: String): ParserConfig? {
            return runCatching {
                val obj = JSONObject(jsonStr)
                val version = obj.optString("config_version", "remote")
                val packages = obj.optJSONArray("driver_packages")?.toStringList()?.toSet()
                    ?.takeIf { it.isNotEmpty() } ?: DEFAULT.driverPackages
                val remoteTriggers = obj.optJSONArray("offer_trigger_words")?.toStringList().orEmpty()
                val triggers = (DEFAULT.offerTriggerWords + remoteTriggers.map { it.lowercase() }).distinct()
                val remoteIgnores = obj.optJSONArray("ignore_ui_labels")?.toStringList().orEmpty()
                val ignores = (DEFAULT.ignoreUiLabels + remoteIgnores.map { it.lowercase() }).distinct()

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
                    val promos = mutableMapOf<String, PromoCodeRule>()
                    val promosObj = billingObj.optJSONObject("promo_codes")
                    if (promosObj != null) {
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
                    }
                    val blockedSet = mutableSetOf<String>()
                    val blockedArr = billingObj.optJSONArray("blocked_phones")
                    if (blockedArr != null) {
                        for (i in 0 until blockedArr.length()) {
                            val raw = blockedArr.optString(i, "").trim()
                            if (raw.isNotEmpty()) blockedSet.add(raw)
                        }
                    }
                    val validKeysSet = mutableSetOf<String>()
                    val keysArr = billingObj.optJSONArray("valid_license_keys")
                    if (keysArr != null) {
                        for (i in 0 until keysArr.length()) {
                            val raw = keysArr.optString(i, "").trim().uppercase()
                            if (raw.isNotEmpty()) validKeysSet.add(raw)
                        }
                    }
                    BillingConfig(
                        trialDays = billingObj.optInt("trial_days", BillingConfig.DEFAULT.trialDays).coerceAtLeast(0),
                        quarterlyPriceInr = billingObj.optInt("quarterly_price_inr", BillingConfig.DEFAULT.quarterlyPriceInr).coerceAtLeast(1),
                        yearlyPriceInr = billingObj.optInt("yearly_price_inr", BillingConfig.DEFAULT.yearlyPriceInr).coerceAtLeast(1),
                        checkoutProvider = billingObj.optString("checkout_provider", "Dodo Payments").trim().ifEmpty { "Dodo Payments" },
                        paymentLinkQuarterly = billingObj.optString("payment_link_quarterly", "").trim(),
                        paymentLinkYearly = billingObj.optString("payment_link_yearly", "").trim(),
                        promoCodes = if (promos.isNotEmpty()) promos else BillingConfig.DEFAULT_PROMOS,
                        betaEnabled = billingObj.optBoolean("beta_enabled", true),
                        blockedPhones = blockedSet,
                        validLicenseKeys = validKeysSet,
                        killMessage = billingObj.optString("kill_message", "").trim()
                    )
                } else {
                    BillingConfig.DEFAULT
                }

                val annObj = obj.optJSONObject("announcement")
                val announcement = if (annObj != null) {
                    AnnouncementConfig(
                        enabled = annObj.optBoolean("enabled", false),
                        id = annObj.optString("id", "").trim(),
                        title = annObj.optString("title", "").trim(),
                        body = annObj.optString("body", "").trim(),
                        ctaLabel = annObj.optString("cta_label", "").trim(),
                        ctaUrl = annObj.optString("cta_url", "").trim(),
                        dismissible = annObj.optBoolean("dismissible", true)
                    )
                } else {
                    AnnouncementConfig()
                }

                ParserConfig(
                    configVersion = version,
                    driverPackages = packages,
                    offerTriggerWords = triggers.map { it.lowercase() },
                    ignoreUiLabels = ignores.map { it.lowercase() },
                    prefixFareRegex = prefixRegex,
                    suffixFareRegex = suffixRegex,
                    distanceRegex = distRegex,
                    billing = billing,
                    tomtomApiKey = obj.optString("tomtom_api_key", "").trim().ifBlank { DEFAULT.tomtomApiKey },
                    announcement = announcement
                )
            }.getOrNull()
        }

        fun platformName(packageName: String): String = when {
            packageName.contains("uber", ignoreCase = true) -> "Uber"
            packageName.contains("rapido", ignoreCase = true) -> "Rapido"
            packageName.contains("grab", ignoreCase = true) -> "Grab"
            packageName.contains("ola", ignoreCase = true) -> "Ola"
            packageName.contains("indriver", ignoreCase = true) -> "inDrive"
            packageName.contains("nammayatri", ignoreCase = true) -> "Namma Yatri"
            else -> "Ride"
        }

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
