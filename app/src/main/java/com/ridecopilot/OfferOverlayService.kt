package com.ridecopilot

import android.animation.ObjectAnimator
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

class OfferOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overlayAtBottom: Boolean = false
    private var overlayRemoving: Boolean = false
    private var countdownAnimator: ObjectAnimator? = null
    private var overlayShownMs: Long = 0L
    private var activeOverlayVerdict: String = ""
    private var activeOverlayHeadline: String = ""
    private var activeOverlayEntryId: String? = null
    private var activeOverlayNetProfit: Double = 0.0
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var pendingSpeech: Pair<String, String>? = null

    private val handler = Handler(Looper.getMainLooper())
    private val autoDismissRunnable = Runnable {
        logOverlayDismiss("auto_timeout")
        dismissOverlayAnimated()
    }
    private val idleStopRunnable = Runnable {
        if (overlayView == null && !overlayRemoving) {
            stopSelf()
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as? WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) return START_NOT_STICKY
        handler.removeCallbacks(idleStopRunnable)

        if (intent.action == ACTION_DISMISS) {
            val reason = intent.getStringExtra(EXTRA_DISMISS_REASON) ?: "programmatic_dismiss"
            logOverlayDismiss(reason)
            removeOverlay()
            scheduleIdleStop()
            return START_NOT_STICKY
        }

        val config = ConfigStore(applicationContext)
        val parserCfg = RemoteConfigManager.getActiveConfig(applicationContext)
        val verdictName = intent.getStringExtra(EXTRA_VERDICT) ?: DecisionVerdict.MAYBE.name
        val verdict = runCatching { DecisionVerdict.valueOf(verdictName) }.getOrDefault(DecisionVerdict.MAYBE)
        val platform = intent.getStringExtra(EXTRA_PLATFORM) ?: ""
        val headline = intent.getStringExtra(EXTRA_HEADLINE) ?: ""
        val subtitle = intent.getStringExtra(EXTRA_SUBTITLE) ?: ""
        val routeLine = intent.getStringExtra(EXTRA_ROUTE_LINE) ?: subtitle.substringAfter("\n", subtitle)
        val entryId = intent.getStringExtra(EXTRA_ENTRY_ID)
        val currency = intent.getStringExtra(EXTRA_CURRENCY) ?: config.currencySymbol
        val netProfit = intent.getDoubleExtra(EXTRA_NET_PROFIT, 0.0)
        val netPerKm = intent.getDoubleExtra(EXTRA_NET_PER_KM, 0.0)
        val totalKm = intent.getDoubleExtra(EXTRA_TOTAL_KM, 0.0)
        val hasHourly = intent.getBooleanExtra(EXTRA_HAS_HOURLY, false)
        val netPerHour = intent.getDoubleExtra(EXTRA_NET_PER_HOUR, 0.0)
        val speak = intent.getBooleanExtra(EXTRA_SPEAK, false)
        val voiceText = intent.getStringExtra(EXTRA_VOICE_TEXT) ?: ""
        val durationMs = intent.getLongExtra(EXTRA_DURATION_MS, config.overlayDurationSec * 1000L)
            .coerceIn(4_000L, 45_000L)

        val lang = config.appLanguage
        val placeAtBottom = when (config.overlayPositionMode.uppercase()) {
            "BOTTOM" -> true
            "TOP" -> false
            else -> {
                val pLower = platform.lowercase()
                if (pLower.isNotBlank()) {
                    parserCfg.tuning.bottomOverlayPlatforms.any { pLower.contains(it) }
                } else {
                    parserCfg.tuning.bottomOverlayPlatforms.any { headline.contains(it, ignoreCase = true) }
                }
            }
        }

        showOverlay(
            verdict = verdict,
            headline = headline,
            routeLine = routeLine,
            entryId = entryId,
            currency = currency,
            netProfit = netProfit,
            netPerKm = netPerKm,
            totalKm = totalKm,
            netPerHour = if (hasHourly) netPerHour else null,
            placeAtBottom = placeAtBottom,
            lang = lang,
            durationMs = durationMs
        )

        if (speak && voiceText.isNotBlank()) {
            speakAdvice(voiceText, lang)
        }

        return START_NOT_STICKY
    }

    private fun speakAdvice(text: String, lang: String) {
        if (tts == null) {
            pendingSpeech = text to lang
            tts = TextToSpeech(applicationContext) { status ->
                ttsReady = (status == TextToSpeech.SUCCESS)
                val queued = pendingSpeech
                pendingSpeech = null
                if (ttsReady && queued != null) {
                    runCatching {
                        tts?.language = AppStrings.ttsLocale(queued.second)
                        tts?.speak(queued.first, TextToSpeech.QUEUE_FLUSH, null, "tafer_offer")
                    }
                }
            }
            return
        }
        if (ttsReady) {
            runCatching {
                tts?.language = AppStrings.ttsLocale(lang)
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tafer_offer")
            }
        } else {
            pendingSpeech = text to lang
        }
    }

    private fun showOverlay(
        verdict: DecisionVerdict,
        headline: String,
        routeLine: String,
        entryId: String?,
        currency: String,
        netProfit: Double,
        netPerKm: Double,
        totalKm: Double,
        netPerHour: Double?,
        placeAtBottom: Boolean,
        lang: String,
        durationMs: Long
    ) {
        removeOverlay()

        val themedContext = ContextThemeWrapper(this, R.style.Theme_RideCopilot)
        val view = LayoutInflater.from(themedContext).inflate(R.layout.overlay_offer_card, null)
        val container = view.findViewById<LinearLayout>(R.id.overlayContainer)
        val tvHeadline = view.findViewById<TextView>(R.id.tvOverlayHeadline)
        val tvMetricPerKmLabel = view.findViewById<TextView>(R.id.tvOverlayMetricPerKmLabel)
        val tvMetricNet = view.findViewById<TextView>(R.id.tvOverlayMetricNet)
        val tvMetricPerKm = view.findViewById<TextView>(R.id.tvOverlayMetricPerKm)
        val tvMetricThirdLabel = view.findViewById<TextView>(R.id.tvOverlayMetricThirdLabel)
        val tvMetricThird = view.findViewById<TextView>(R.id.tvOverlayMetricThird)
        val tvSubtitle = view.findViewById<TextView>(R.id.tvOverlaySubtitle)
        val btnClose = view.findViewById<ImageButton>(R.id.btnCloseOverlay)
        val btnLogRide = view.findViewById<Button>(R.id.btnLogOverlayRide)
        val progressCountdown = view.findViewById<ProgressBar>(R.id.progressOverlayCountdown)

        val (bgRes, badgeBgRes, headlineColorRes, barColorRes) = when (verdict) {
            DecisionVerdict.ACCEPT -> Quad(R.drawable.bg_overlay_green, R.drawable.bg_badge_green, R.color.verdict_green_text, R.color.verdict_green)
            DecisionVerdict.MAYBE -> Quad(R.drawable.bg_overlay_orange, R.drawable.bg_badge_amber, R.color.verdict_amber_text, R.color.verdict_amber)
            DecisionVerdict.DECLINE -> Quad(R.drawable.bg_overlay_red, R.drawable.bg_badge_red, R.color.verdict_red_text, R.color.verdict_red)
        }
        val signalColor = ContextCompat.getColor(themedContext, barColorRes)
        container.setBackgroundResource(bgRes)
        view.findViewById<View>(R.id.viewOverlayAccentBar)?.backgroundTintList =
            android.content.res.ColorStateList.valueOf(signalColor)
        tvHeadline.setBackgroundResource(badgeBgRes)
        tvHeadline.text = headline
        tvHeadline.setTextColor(ContextCompat.getColor(themedContext, headlineColorRes))
        progressCountdown.progressTintList = android.content.res.ColorStateList.valueOf(signalColor)

        val netRounded = netProfit.roundToInt()
        val perKmRounded = (netPerKm * 10.0).roundToInt() / 10.0
        val kmRounded = (totalKm * 10.0).roundToInt() / 10.0
        tvMetricPerKmLabel?.text = AppStrings.metricNetPerKm(lang)
        tvMetricNet.text = "$currency$netRounded"
        tvMetricPerKm.text = "$currency$perKmRounded"
        if (netPerHour != null) {
            tvMetricThirdLabel.text = AppStrings.metricNetPerHour(lang)
            tvMetricThird.text = "$currency${netPerHour.roundToInt()}"
        } else {
            tvMetricThirdLabel.text = AppStrings.metricDistance(lang)
            tvMetricThird.text = "$kmRounded km"
        }

        tvSubtitle.text = routeLine
        btnLogRide.text = AppStrings.overlayLogBtn(lang)
        btnLogRide.setTextColor(ContextCompat.getColor(themedContext, R.color.on_primary))
        btnLogRide.setOnClickListener {
            RideHistoryStore(applicationContext).markAcceptedById(entryId)
            logOverlayDismiss("logged_ride")
            Toast.makeText(applicationContext, AppStrings.rideLoggedToast(lang), Toast.LENGTH_SHORT).show()
            dismissOverlayAnimated()
        }
        btnClose.setOnClickListener {
            logOverlayDismiss("manual_close")
            dismissOverlayAnimated()
        }
        UiMotion.attachPressScale(btnLogRide)

        val density = resources.displayMetrics.density
        val yOffsetPx = ((if (placeAtBottom) 84 else 68) * density).roundToInt()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (placeAtBottom) Gravity.BOTTOM else Gravity.TOP) or Gravity.CENTER_HORIZONTAL
            y = yOffsetPx
        }

        val added = runCatching {
            windowManager?.addView(view, params)
            true
        }.onFailure { err ->
            RemoteLogUploader.sendErrorEvent(
                context = applicationContext,
                component = "OfferOverlayService.addView",
                throwable = err,
                details = mapOf("verdict" to verdict.name, "place_bottom" to placeAtBottom)
            )
        }.getOrDefault(false)

        if (!added) {
            scheduleIdleStop()
            return
        }

        overlayView = view
        overlayAtBottom = placeAtBottom
        overlayRemoving = false
        overlayShownMs = System.currentTimeMillis()
        activeOverlayVerdict = verdict.name
        activeOverlayHeadline = headline
        activeOverlayEntryId = entryId
        activeOverlayNetProfit = netProfit

        UiMotion.animateOverlayEnter(container, placeAtBottom)

        progressCountdown.progress = 1000
        countdownAnimator = ObjectAnimator.ofInt(progressCountdown, "progress", 1000, 0).apply {
            duration = durationMs
            interpolator = LinearInterpolator()
            start()
        }

        handler.removeCallbacks(autoDismissRunnable)
        handler.postDelayed(autoDismissRunnable, durationMs)
    }

    private fun logOverlayDismiss(reason: String) {
        if (overlayView == null || overlayShownMs == 0L) return
        val visibleMs = (System.currentTimeMillis() - overlayShownMs).coerceAtLeast(0L)
        val action = when (reason) {
            "logged_ride" -> "RideLoggedFromOverlay"
            "manual_close" -> "OverlayClosedManually"
            "tomtom_filtered" -> "OverlayDismissedByTrafficFilter"
            "settings_filtered" -> "OverlayDismissedBySettingChange"
            else -> "OverlayAutoDismissed"
        }
        RemoteLogUploader.sendUserActionEvent(
            context = applicationContext,
            action = action,
            details = mapOf(
                "verdict" to activeOverlayVerdict,
                "headline" to activeOverlayHeadline,
                "entry_id" to activeOverlayEntryId,
                "net_profit" to activeOverlayNetProfit,
                "visible_ms" to visibleMs
            )
        )
        overlayShownMs = 0L
    }

    private fun dismissOverlayAnimated() {
        val current = overlayView ?: return
        if (overlayRemoving) return
        overlayRemoving = true
        handler.removeCallbacks(autoDismissRunnable)
        countdownAnimator?.cancel()
        countdownAnimator = null
        val card = current.findViewById<View>(R.id.overlayContainer) ?: current
        UiMotion.animateOverlayExit(card, overlayAtBottom) {
            if (overlayView === current) {
                runCatching { windowManager?.removeView(current) }
                overlayView = null
            }
            overlayRemoving = false
            scheduleIdleStop()
        }
    }

    private fun scheduleIdleStop() {
        handler.removeCallbacks(idleStopRunnable)
        handler.postDelayed(idleStopRunnable, IDLE_STOP_DELAY_MS)
    }

    private fun removeOverlay() {
        handler.removeCallbacks(autoDismissRunnable)
        countdownAnimator?.cancel()
        countdownAnimator = null
        overlayRemoving = false
        overlayView?.let {
            it.findViewById<View>(R.id.overlayContainer)?.animate()?.cancel()
            runCatching { windowManager?.removeView(it) }
            overlayView = null
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        removeOverlay()
        runCatching {
            tts?.stop()
            tts?.shutdown()
            tts = null
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val IDLE_STOP_DELAY_MS = 45_000L
        private const val ACTION_DISMISS = "com.ridecopilot.ACTION_DISMISS_OVERLAY"
        private const val EXTRA_DISMISS_REASON = "dismiss_reason"
        private const val EXTRA_VERDICT = "verdict"
        private const val EXTRA_PLATFORM = "platform"
        private const val EXTRA_HEADLINE = "headline"
        private const val EXTRA_SUBTITLE = "subtitle"
        private const val EXTRA_ROUTE_LINE = "route_line"
        private const val EXTRA_ENTRY_ID = "entry_id"
        private const val EXTRA_CURRENCY = "currency"
        private const val EXTRA_NET_PROFIT = "net_profit"
        private const val EXTRA_NET_PER_KM = "net_per_km"
        private const val EXTRA_TOTAL_KM = "total_km"
        private const val EXTRA_HAS_HOURLY = "has_hourly"
        private const val EXTRA_NET_PER_HOUR = "net_per_hour"
        private const val EXTRA_SPEAK = "speak"
        private const val EXTRA_VOICE_TEXT = "voice_text"
        private const val EXTRA_DURATION_MS = "duration_ms"

        fun show(
            context: Context,
            eval: OfferEvaluation,
            speak: Boolean = false,
            entryId: String? = null,
            currencySymbol: String = "₹",
            durationMs: Long? = null
        ) {
            val store = ConfigStore(context.applicationContext)
            val effectiveDurationMs = durationMs ?: (store.overlayDurationSec * 1000L)
            val routeLine = eval.filterReason
                ?: eval.subtitle.substringAfter("\n", "")
            val intent = Intent(context, OfferOverlayService::class.java).apply {
                putExtra(EXTRA_VERDICT, eval.verdict.name)
                putExtra(EXTRA_PLATFORM, eval.platform)
                putExtra(EXTRA_HEADLINE, eval.headline)
                putExtra(EXTRA_SUBTITLE, eval.subtitle)
                putExtra(EXTRA_ROUTE_LINE, routeLine)
                putExtra(EXTRA_ENTRY_ID, entryId)
                putExtra(EXTRA_CURRENCY, currencySymbol)
                putExtra(EXTRA_NET_PROFIT, eval.netProfit)
                putExtra(EXTRA_NET_PER_KM, eval.netPerKm)
                putExtra(EXTRA_TOTAL_KM, eval.totalKm)
                putExtra(EXTRA_HAS_HOURLY, eval.netPerHour != null)
                putExtra(EXTRA_NET_PER_HOUR, eval.netPerHour ?: 0.0)
                putExtra(EXTRA_SPEAK, speak)
                putExtra(EXTRA_VOICE_TEXT, eval.voiceText)
                putExtra(EXTRA_DURATION_MS, effectiveDurationMs)
            }
            runCatching { context.startService(intent) }
        }

        fun dismiss(context: Context, reason: String = "settings_filtered") {
            val intent = Intent(context, OfferOverlayService::class.java).apply {
                action = ACTION_DISMISS
                putExtra(EXTRA_DISMISS_REASON, reason)
            }
            runCatching { context.startService(intent) }
        }
    }
}
