package com.ridecopilot

import android.animation.ObjectAnimator
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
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
import kotlin.math.roundToInt

class OfferOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var countdownAnimator: ObjectAnimator? = null

    private val handler = Handler(Looper.getMainLooper())
    private val autoDismissRunnable = Runnable { removeOverlay() }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) return START_NOT_STICKY

        val verdictName = intent.getStringExtra(EXTRA_VERDICT) ?: DecisionVerdict.MAYBE.name
        val verdict = runCatching { DecisionVerdict.valueOf(verdictName) }.getOrDefault(DecisionVerdict.MAYBE)
        val headline = intent.getStringExtra(EXTRA_HEADLINE) ?: ""
        val subtitle = intent.getStringExtra(EXTRA_SUBTITLE) ?: ""
        val routeLine = intent.getStringExtra(EXTRA_ROUTE_LINE) ?: subtitle.substringAfter("\n", subtitle)
        val entryId = intent.getStringExtra(EXTRA_ENTRY_ID)
        val currency = intent.getStringExtra(EXTRA_CURRENCY) ?: "₹"
        val netProfit = intent.getDoubleExtra(EXTRA_NET_PROFIT, 0.0)
        val netPerKm = intent.getDoubleExtra(EXTRA_NET_PER_KM, 0.0)
        val totalKm = intent.getDoubleExtra(EXTRA_TOTAL_KM, 0.0)
        val hasHourly = intent.getBooleanExtra(EXTRA_HAS_HOURLY, false)
        val netPerHour = intent.getDoubleExtra(EXTRA_NET_PER_HOUR, 0.0)

        val lang = ConfigStore(applicationContext).appLanguage
        val placeAtBottom = headline.contains("Rapido", ignoreCase = true)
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
            lang = lang
        )

        return START_NOT_STICKY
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
        lang: String
    ) {
        removeOverlay()

        val themedContext = ContextThemeWrapper(this, R.style.Theme_RideCopilot)
        val view = LayoutInflater.from(themedContext).inflate(R.layout.overlay_offer_card, null)
        val container = view.findViewById<LinearLayout>(R.id.overlayContainer)
        val tvHeadline = view.findViewById<TextView>(R.id.tvOverlayHeadline)
        val tvMetricNet = view.findViewById<TextView>(R.id.tvOverlayMetricNet)
        val tvMetricPerKm = view.findViewById<TextView>(R.id.tvOverlayMetricPerKm)
        val tvMetricThirdLabel = view.findViewById<TextView>(R.id.tvOverlayMetricThirdLabel)
        val tvMetricThird = view.findViewById<TextView>(R.id.tvOverlayMetricThird)
        val tvSubtitle = view.findViewById<TextView>(R.id.tvOverlaySubtitle)
        val btnClose = view.findViewById<ImageButton>(R.id.btnCloseOverlay)
        val btnLogRide = view.findViewById<Button>(R.id.btnLogOverlayRide)
        val progressCountdown = view.findViewById<ProgressBar>(R.id.progressOverlayCountdown)

        val (bgRes, accentHex, icon) = when (verdict) {
            DecisionVerdict.ACCEPT -> Triple(R.drawable.bg_overlay_green, "#15803D", "🟢")
            DecisionVerdict.MAYBE -> Triple(R.drawable.bg_overlay_orange, "#C2410C", "🟠")
            DecisionVerdict.DECLINE -> Triple(R.drawable.bg_overlay_red, "#B91C1C", "🔴")
        }
        container.setBackgroundResource(bgRes)
        tvHeadline.text = "$icon $headline"

        val netRounded = netProfit.roundToInt()
        val perKmRounded = (netPerKm * 10.0).roundToInt() / 10.0
        val kmRounded = (totalKm * 10.0).roundToInt() / 10.0
        tvMetricNet.text = "$currency$netRounded"
        tvMetricPerKm.text = "$currency$perKmRounded"
        if (netPerHour != null) {
            tvMetricThirdLabel.text = "NET / HR"
            tvMetricThird.text = "$currency${netPerHour.roundToInt()}"
        } else {
            tvMetricThirdLabel.text = "DISTANCE"
            tvMetricThird.text = "$kmRounded km"
        }

        tvSubtitle.text = routeLine
        btnLogRide.text = AppStrings.overlayLogBtn(lang)
        btnLogRide.setTextColor(Color.parseColor(accentHex))
        btnLogRide.setOnClickListener {
            RideHistoryStore(applicationContext).markAcceptedById(entryId)
            Toast.makeText(applicationContext, "Ride logged to Dashboard", Toast.LENGTH_SHORT).show()
            removeOverlay()
        }
        btnClose.setOnClickListener { removeOverlay() }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (placeAtBottom) Gravity.BOTTOM else Gravity.TOP) or Gravity.CENTER_HORIZONTAL
            y = if (placeAtBottom) 220 else 200
        }

        windowManager?.addView(view, params)
        overlayView = view

        progressCountdown.progress = 1000
        countdownAnimator = ObjectAnimator.ofInt(progressCountdown, "progress", 1000, 0).apply {
            duration = DISPLAY_DURATION_MS
            interpolator = LinearInterpolator()
            start()
        }

        handler.removeCallbacks(autoDismissRunnable)
        handler.postDelayed(autoDismissRunnable, DISPLAY_DURATION_MS)
    }

    private fun removeOverlay() {
        handler.removeCallbacks(autoDismissRunnable)
        countdownAnimator?.cancel()
        countdownAnimator = null
        overlayView?.let {
            runCatching { windowManager?.removeView(it) }
            overlayView = null
        }
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val DISPLAY_DURATION_MS = 12_000L
        private const val EXTRA_VERDICT = "verdict"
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

        fun show(
            context: Context,
            eval: OfferEvaluation,
            speak: Boolean = false,
            entryId: String? = null,
            currencySymbol: String = "₹"
        ) {
            val routeLine = eval.filterReason
                ?: eval.subtitle.substringAfter("\n", "")
            val intent = Intent(context, OfferOverlayService::class.java).apply {
                putExtra(EXTRA_VERDICT, eval.verdict.name)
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
            }
            runCatching { context.startService(intent) }
        }
    }
}
