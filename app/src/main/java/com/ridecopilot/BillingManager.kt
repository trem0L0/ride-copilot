package com.ridecopilot

import android.content.Context
import android.os.Handler
import android.os.Looper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

enum class SubscriptionState {
    PRO,
    TRIAL,
    EXPIRED
}

data class AccessStatus(
    val state: SubscriptionState,
    val daysRemaining: Int,
    val label: String
)

data class PromoResult(
    val ok: Boolean,
    val message: String,
    val unlockedPro: Boolean = false,
    val discountPercent: Int = 0
)

data class LicenseResult(
    val ok: Boolean,
    val message: String
)

object BillingManager {

    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val LICENSE_SYNC_INTERVAL_MS = 15L * 60L * 1000L
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val executor by lazy { Executors.newSingleThreadExecutor() }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun normalizePhoneDigits(raw: String): String =
        raw.filter { it.isDigit() }

    fun isPhoneBlocked(driverPhone: String, blockedPhones: Set<String>): Boolean {
        if (blockedPhones.isEmpty()) return false
        val d = normalizePhoneDigits(driverPhone)
        if (d.length < 7) return false
        val dLast10 = if (d.length >= 10) d.takeLast(10) else d
        return blockedPhones.any { entry ->
            val b = normalizePhoneDigits(entry)
            if (b.length < 7) false
            else {
                val bLast10 = if (b.length >= 10) b.takeLast(10) else b
                d == b || dLast10 == bLast10
            }
        }
    }

    internal fun effectiveNowMs(nowMs: Long, maxObservedClockMs: Long): Long =
        if (maxObservedClockMs > 0L) max(nowMs, maxObservedClockMs) else nowMs

    internal fun evaluateAccessStatus(
        serverBlocked: Boolean,
        serverBlockMessage: String,
        driverPhone: String,
        lastPaymentUtr: String,
        firstLaunchMs: Long,
        proExpiresAtMs: Long,
        appliedPromoCode: String,
        maxObservedClockMs: Long,
        billingConfig: BillingConfig,
        nowMs: Long
    ): AccessStatus {
        if (serverBlocked) {
            val msg = serverBlockMessage.ifBlank {
                billingConfig.killMessage.ifBlank {
                    "ACCESS PAUSED · Contact support"
                }
            }
            return AccessStatus(
                state = SubscriptionState.EXPIRED,
                daysRemaining = 0,
                label = msg
            )
        }

        val currentMs = effectiveNowMs(nowMs, maxObservedClockMs)

        if (isPhoneBlocked(driverPhone, billingConfig.blockedPhones)) {
            val msg = billingConfig.killMessage.ifBlank {
                "ACCESS PAUSED · Free trial ended — upgrade to continue"
            }
            return AccessStatus(
                state = SubscriptionState.EXPIRED,
                daysRemaining = 0,
                label = msg
            )
        }

        val activePaidKey = lastPaymentUtr.trim().uppercase()
        val hasVerifiedPaidKey = activePaidKey.isNotEmpty() &&
            (activePaidKey in billingConfig.validLicenseKeys || proExpiresAtMs > currentMs)
        if (!billingConfig.betaEnabled && !hasVerifiedPaidKey) {
            val msg = billingConfig.killMessage.ifBlank {
                "FREE BETA ENDED · Upgrade to Pro to continue"
            }
            return AccessStatus(
                state = SubscriptionState.EXPIRED,
                daysRemaining = 0,
                label = msg
            )
        }

        if (proExpiresAtMs > currentMs) {
            val days = ceil((proExpiresAtMs - currentMs).toDouble() / DAY_MS).toInt().coerceAtLeast(1)
            val promoTag = appliedPromoCode.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
            return AccessStatus(
                state = SubscriptionState.PRO,
                daysRemaining = days,
                label = "PRO ACTIVE · $days days left$promoTag"
            )
        }

        val trialEnd = firstLaunchMs + billingConfig.trialDays * DAY_MS
        if (trialEnd > currentMs) {
            val days = ceil((trialEnd - currentMs).toDouble() / DAY_MS).toInt().coerceAtLeast(1)
            return AccessStatus(
                state = SubscriptionState.TRIAL,
                daysRemaining = days,
                label = "FREE TRIAL · $days days left"
            )
        }

        return AccessStatus(
            state = SubscriptionState.EXPIRED,
            daysRemaining = 0,
            label = "TRIAL EXPIRED · Upgrade or enter promo code"
        )
    }

    fun getAccessStatus(
        config: ConfigStore,
        billingConfig: BillingConfig,
        nowMs: Long = System.currentTimeMillis()
    ): AccessStatus {
        val highWater = config.maxObservedClockMs
        if (highWater > 0L && nowMs > highWater) {
            config.maxObservedClockMs = nowMs
        }
        return evaluateAccessStatus(
            serverBlocked = config.serverBlocked,
            serverBlockMessage = config.serverBlockMessage,
            driverPhone = config.driverPhone,
            lastPaymentUtr = config.lastPaymentUtr,
            firstLaunchMs = config.firstLaunchMs,
            proExpiresAtMs = config.proExpiresAtMs,
            appliedPromoCode = config.appliedPromoCode,
            maxObservedClockMs = highWater,
            billingConfig = billingConfig,
            nowMs = nowMs
        )
    }

    fun hasActiveAccess(
        config: ConfigStore,
        billingConfig: BillingConfig,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = getAccessStatus(config, billingConfig, nowMs).state != SubscriptionState.EXPIRED

    fun discountedPrice(basePrice: Int, discountPercent: Int): Int {
        val pct = discountPercent.coerceIn(0, 100)
        return max(0, (basePrice * (100 - pct) / 100.0).roundToInt())
    }

    fun applyPromoCode(
        context: Context,
        rawCode: String,
        config: ConfigStore,
        billingConfig: BillingConfig,
        nowMs: Long = System.currentTimeMillis()
    ): PromoResult {
        val normalized = rawCode.trim().uppercase()
        if (normalized.isEmpty()) {
            return PromoResult(false, "Please enter a promo code")
        }

        val rule = billingConfig.promoCodes[normalized]
            ?: return PromoResult(false, "Invalid promo code: $normalized")

        config.appliedPromoCode = normalized
        return if (rule.type == "free_days" && rule.days > 0) {
            val baseStart = max(nowMs, config.proExpiresAtMs)
            config.proExpiresAtMs = baseStart + rule.days * DAY_MS
            config.discountPercent = 100
            RemoteLogUploader.sendBillingEvent(
                context,
                "PromoRedeemed",
                mapOf("promo_code" to normalized, "type" to "free_days", "days" to rule.days)
            )
            PromoResult(
                ok = true,
                message = "Unlocked! ${rule.label.ifBlank { "${rule.days} days free Pro" }}",
                unlockedPro = true,
                discountPercent = 100
            )
        } else {
            val pct = rule.percent.coerceIn(1, 100)
            config.discountPercent = pct
            RemoteLogUploader.sendBillingEvent(
                context,
                "PromoApplied",
                mapOf("promo_code" to normalized, "type" to "percent_off", "percent" to pct)
            )
            PromoResult(
                ok = true,
                message = "Promo applied: ${rule.label.ifBlank { "$pct% off" }}",
                unlockedPro = false,
                discountPercent = pct
            )
        }
    }

    fun activateLicenseKeyDetailed(
        context: Context,
        rawKey: String,
        planName: String,
        amountInr: Int,
        durationDays: Int,
        config: ConfigStore,
        nowMs: Long = System.currentTimeMillis(),
        validLicenseKeys: Set<String> = emptySet(),
        fallbackPromoHint: String = ""
    ): LicenseResult {
        val key = rawKey.trim().uppercase()
        if (key.length < 6) {
            return LicenseResult(false, "Key is too short — enter at least 6 characters from your receipt.")
        }
        if (validLicenseKeys.isEmpty()) {
            val hint = fallbackPromoHint.ifBlank { "Use an active beta promo code above for free access!" }
            return LicenseResult(false, "No license keys configured during Beta. $hint")
        }
        if (key !in validLicenseKeys) {
            return LicenseResult(false, "License key not recognized. Double-check your receipt email.")
        }

        val baseStart = max(nowMs, config.proExpiresAtMs)
        config.proExpiresAtMs = baseStart + durationDays * DAY_MS
        config.lastPaymentUtr = key

        RemoteLogUploader.sendBillingEvent(
            context,
            "LicenseActivated",
            mapOf(
                "plan" to planName,
                "amount_inr" to amountInr,
                "license_key" to key,
                "promo_code" to config.appliedPromoCode,
                "duration_days" to durationDays
            )
        )
        return LicenseResult(true, "License activated! Pro unlocked for $durationDays days.")
    }

    fun activateLicenseKey(
        context: Context,
        rawKey: String,
        planName: String,
        amountInr: Int,
        durationDays: Int,
        config: ConfigStore,
        nowMs: Long = System.currentTimeMillis(),
        validLicenseKeys: Set<String> = emptySet()
    ): Boolean = activateLicenseKeyDetailed(
        context, rawKey, planName, amountInr, durationDays, config, nowMs, validLicenseKeys
    ).ok

    fun activateLicenseKeyRemote(
        context: Context,
        rawKey: String,
        config: ConfigStore,
        onDone: (LicenseResult) -> Unit
    ) {
        val key = rawKey.trim().uppercase()
        if (key.length < 6) {
            onDone(LicenseResult(false, "Key is too short — enter at least 6 characters from your receipt."))
            return
        }
        val base = BuildConfig.DEFAULT_API_BASE_URL.trim().trimEnd('/')
        if (!base.startsWith("https://")) {
            onDone(LicenseResult(false, "Backend URL not configured."))
            return
        }
        val appCtx = context.applicationContext
        executor.execute {
            val result = runCatching {
                val payload = JSONObject().apply {
                    put("install_id", config.installId)
                    put("license_key", key)
                }.toString()
                val reqBuilder = Request.Builder()
                    .url("$base/v1/license/activate")
                    .header("User-Agent", "Tafer-Android/${BuildConfig.VERSION_NAME}")
                    .post(payload.toRequestBody(JSON_MEDIA))
                if (BuildConfig.DEFAULT_APP_API_KEY.isNotBlank()) {
                    reqBuilder.header("X-Tafer-Key", BuildConfig.DEFAULT_APP_API_KEY)
                }
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val json = runCatching { JSONObject(body) }.getOrNull()
                    val ok = resp.isSuccessful && (json?.optBoolean("ok", false) == true)
                    val msg = json?.optString("message").orEmpty()
                        .ifBlank { if (ok) "License activated!" else "License key not recognized (HTTP ${resp.code})." }
                    val serverNowMs = json?.optLong("server_now_ms", 0L) ?: 0L
                    if (serverNowMs > 0L) config.advanceClockHighWaterMark(serverNowMs)
                    if (ok) {
                        val expiresAt = json?.optLong("expires_at_ms", 0L) ?: 0L
                        if (expiresAt > 0L) config.proExpiresAtMs = expiresAt
                        config.lastPaymentUtr = key
                        config.serverBlocked = false
                        config.serverBlockMessage = ""
                        RemoteLogUploader.sendBillingEvent(appCtx, "LicenseActivated", mapOf("source" to "server"))
                    }
                    LicenseResult(ok, msg)
                }
            }.getOrElse { err ->
                LicenseResult(false, "Network error: ${err.message ?: "try again"}")
            }
            mainHandler.post { onDone(result) }
        }
    }

    fun applyPromoCodeRemote(
        context: Context,
        rawCode: String,
        config: ConfigStore,
        billingConfig: BillingConfig,
        onDone: (PromoResult) -> Unit
    ) {
        val code = rawCode.trim().uppercase()
        if (code.isEmpty()) {
            onDone(PromoResult(false, "Please enter a promo code"))
            return
        }
        val base = BuildConfig.DEFAULT_API_BASE_URL.trim().trimEnd('/')
        val appCtx = context.applicationContext
        executor.execute {
            val serverResult = if (base.startsWith("https://")) {
                runCatching {
                    val payload = JSONObject().apply {
                        put("install_id", config.installId)
                        put("code", code)
                    }.toString()
                    val reqBuilder = Request.Builder()
                        .url("$base/v1/promo/redeem")
                        .header("User-Agent", "Tafer-Android/${BuildConfig.VERSION_NAME}")
                        .post(payload.toRequestBody(JSON_MEDIA))
                    if (BuildConfig.DEFAULT_APP_API_KEY.isNotBlank()) {
                        reqBuilder.header("X-Tafer-Key", BuildConfig.DEFAULT_APP_API_KEY)
                    }
                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        val json = runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull()
                        val serverNowMs = json?.optLong("server_now_ms", 0L) ?: 0L
                        if (serverNowMs > 0L) config.advanceClockHighWaterMark(serverNowMs)
                        if (resp.isSuccessful && json?.optBoolean("ok", false) == true) {
                            val unlocked = json.optBoolean("unlocked_pro", false)
                            val pct = json.optInt("discount_percent", 0)
                            val exp = json.optLong("expires_at_ms", 0L)
                            config.appliedPromoCode = code
                            if (unlocked && exp > 0L) {
                                config.proExpiresAtMs = exp
                                config.discountPercent = 100
                            } else if (pct > 0) {
                                config.discountPercent = pct
                            }
                            PromoResult(true, json.optString("message").ifBlank { "Promo applied!" }, unlocked, pct)
                        } else if (resp.code == 409) {
                            PromoResult(false, json?.optString("message").orEmpty().ifBlank { "Promo already used" })
                        } else {
                            null // Fall through to local beta promo config if not seeded in D1 yet
                        }
                    }
                }.getOrNull()
            } else null

            // shortcut: falls back to local parser_config promoCodes until all promos are seeded in D1
            val finalResult = serverResult ?: applyPromoCode(appCtx, code, config, billingConfig)
            mainHandler.post { onDone(finalResult) }
        }
    }

    fun syncLicenseStatusAsync(
        context: Context,
        force: Boolean = false,
        onDone: ((Boolean) -> Unit)? = null
    ) {
        val base = BuildConfig.DEFAULT_API_BASE_URL.trim().trimEnd('/')
        if (!base.startsWith("https://")) {
            onDone?.let { cb -> mainHandler.post { cb(false) } }
            return
        }
        val appCtx = context.applicationContext
        val config = ConfigStore(appCtx)
        val now = System.currentTimeMillis()
        if (!force && (now - config.lastLicenseSyncMs) in 0 until LICENSE_SYNC_INTERVAL_MS) {
            onDone?.let { cb -> mainHandler.post { cb(false) } }
            return
        }
        executor.execute {
            val changed = runCatching {
                val payload = JSONObject().apply {
                    put("install_id", config.installId)
                }.toString()
                val reqBuilder = Request.Builder()
                    .url("$base/v1/license/status")
                    .header("User-Agent", "Tafer-Android/${BuildConfig.VERSION_NAME}")
                    .post(payload.toRequestBody(JSON_MEDIA))
                if (BuildConfig.DEFAULT_APP_API_KEY.isNotBlank()) {
                    reqBuilder.header("X-Tafer-Key", BuildConfig.DEFAULT_APP_API_KEY)
                }
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val json = runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull()
                        ?: return@use false
                    if (!json.optBoolean("ok", false)) return@use false

                    config.lastLicenseSyncMs = System.currentTimeMillis()
                    val serverNowMs = json.optLong("server_now_ms", 0L)
                    if (serverNowMs > 0L) config.advanceClockHighWaterMark(serverNowMs)

                    val prevBlocked = config.serverBlocked
                    val prevMsg = config.serverBlockMessage
                    val prevExp = config.proExpiresAtMs

                    val blocked = json.optBoolean("blocked", false)
                    val blockMsg = if (blocked) json.optString("message", "") else ""
                    config.serverBlocked = blocked
                    config.serverBlockMessage = blockMsg

                    val state = json.optString("state", "")
                    val expiresAt = json.optLong("expires_at_ms", 0L)
                    if (state == "PRO" && expiresAt > 0L) {
                        config.proExpiresAtMs = expiresAt
                    } else if ((state == "EXPIRED" || blocked) && config.lastPaymentUtr.isNotBlank()) {
                        config.proExpiresAtMs = 0L
                    }

                    prevBlocked != config.serverBlocked ||
                        prevMsg != config.serverBlockMessage ||
                        prevExp != config.proExpiresAtMs
                }
            }.getOrDefault(false)
            onDone?.let { cb -> mainHandler.post { cb(changed) } }
        }
    }

    fun buildCheckoutUrl(
        baseUrl: String,
        promoCode: String,
        testerAlias: String
    ): String {
        val trimmed = baseUrl.trim()
        if (trimmed.isBlank()) return ""
        val sep = if (trimmed.contains("?")) "&" else "?"
        val enc = { s: String -> URLEncoder.encode(s, StandardCharsets.UTF_8.name()) }
        val params = mutableListOf("metadata_driver=${enc(testerAlias.ifBlank { "driver" })}")
        if (promoCode.isNotBlank()) {
            params.add("discount_code=${enc(promoCode.trim().uppercase())}")
        }
        return "$trimmed$sep${params.joinToString("&")}"
    }
}
