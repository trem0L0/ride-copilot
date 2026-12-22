package com.ridecopilot

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import kotlin.math.roundToInt

/**
 * Lightweight, zero-dependency in-app preview of the floating offer banner.
 * Reuses overlay_offer_card.xml so drivers always see the exact live design
 * even before granting the Display Over Other Apps permission.
 */
object BannerPreviewDialog {

    fun show(
        activity: Activity,
        eval: OfferEvaluation,
        currencySymbol: String,
        noteText: String,
        onLogClick: (() -> Unit)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return

        val lang = ConfigStore(activity.applicationContext).appLanguage
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val density = activity.resources.displayMetrics.density
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (12 * density).roundToInt()
            setPadding(pad, pad, pad, pad)
        }

        val cardWrapper = activity.layoutInflater.inflate(R.layout.overlay_offer_card, root, false)
        val container = cardWrapper.findViewById<LinearLayout>(R.id.overlayContainer)

        val bgRes = when (eval.verdict) {
            DecisionVerdict.ACCEPT -> R.drawable.bg_overlay_green
            DecisionVerdict.MAYBE -> R.drawable.bg_overlay_orange
            DecisionVerdict.DECLINE -> R.drawable.bg_overlay_red
        }
        val headlineColor = when (eval.verdict) {
            DecisionVerdict.ACCEPT -> ContextCompat.getColor(activity, R.color.verdict_green_text)
            DecisionVerdict.MAYBE -> ContextCompat.getColor(activity, R.color.verdict_amber_text)
            DecisionVerdict.DECLINE -> ContextCompat.getColor(activity, R.color.verdict_red_text)
        }
        val signalColor = when (eval.verdict) {
            DecisionVerdict.ACCEPT -> ContextCompat.getColor(activity, R.color.verdict_green)
            DecisionVerdict.MAYBE -> ContextCompat.getColor(activity, R.color.verdict_amber)
            DecisionVerdict.DECLINE -> ContextCompat.getColor(activity, R.color.verdict_red)
        }

        val badgeBgRes = when (eval.verdict) {
            DecisionVerdict.ACCEPT -> R.drawable.bg_badge_green
            DecisionVerdict.MAYBE -> R.drawable.bg_badge_amber
            DecisionVerdict.DECLINE -> R.drawable.bg_badge_red
        }
        container.setBackgroundResource(bgRes)
        cardWrapper.findViewById<View>(R.id.viewOverlayAccentBar)?.backgroundTintList =
            ColorStateList.valueOf(signalColor)
        cardWrapper.findViewById<TextView>(R.id.tvOverlayHeadline).apply {
            text = eval.headline
            setTextColor(headlineColor)
            setBackgroundResource(badgeBgRes)
        }

        val netPerKmR = (eval.netPerKm * 10.0).roundToInt() / 10.0
        val totalKmR = (eval.totalKm * 10.0).roundToInt() / 10.0
        cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricPerKmLabel)?.text = AppStrings.metricNetPerKm(lang)
        cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricNet).text = "$currencySymbol${eval.netProfit.roundToInt()}"
        cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricPerKm).text = "$currencySymbol$netPerKmR"
        val hourly = eval.netPerHour
        if (hourly != null) {
            cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricThirdLabel).text = AppStrings.metricNetPerHour(lang)
            cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricThird).text = "$currencySymbol${hourly.roundToInt()}"
        } else {
            cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricThirdLabel).text = AppStrings.metricDistance(lang)
            cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricThird).text = "$totalKmR km"
        }
        cardWrapper.findViewById<TextView>(R.id.tvOverlaySubtitle).text =
            eval.filterReason ?: eval.subtitle.substringAfter("\n", eval.subtitle)

        cardWrapper.findViewById<Button>(R.id.btnLogOverlayRide).visibility = View.GONE
        cardWrapper.findViewById<ImageButton>(R.id.btnCloseOverlay).visibility = View.GONE
        cardWrapper.findViewById<ProgressBar>(R.id.progressOverlayCountdown).apply {
            progress = 720
            progressTintList = android.content.res.ColorStateList.valueOf(signalColor)
        }
        val bubblePreview = TextView(activity).apply {
            text = "TAFER"
            setTextColor(ContextCompat.getColor(activity, R.color.on_primary))
            textSize = 11f
            typeface = ResourcesCompat.getFont(activity, R.font.plus_jakarta_sans_bold)
            gravity = Gravity.CENTER
            setPadding(
                (12 * density).roundToInt(),
                (7 * density).roundToInt(),
                (12 * density).roundToInt(),
                (7 * density).roundToInt()
            )
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 999f
                setColor(ContextCompat.getColor(activity, R.color.primary))
            }
            elevation = 4f * density
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.END
                bottomMargin = (8 * density).roundToInt()
                marginEnd = (12 * density).roundToInt()
            }
        }
        root.addView(bubblePreview)
        root.addView(cardWrapper)

        val note = TextView(activity).apply {
            text = noteText
            setTextColor(ContextCompat.getColor(activity, R.color.text_primary))
            textSize = 12.5f
            gravity = Gravity.CENTER
            setLineSpacing(2f * density, 1f)
            val hp = (14 * density).roundToInt()
            val vp = (10 * density).roundToInt()
            setPadding(hp, vp, hp, vp)
            setBackgroundResource(R.drawable.bg_preview_note)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (10 * density).roundToInt()
                marginStart = (12 * density).roundToInt()
                marginEnd = (12 * density).roundToInt()
            }
            setOnClickListener { runCatching { dialog.dismiss() } }
        }
        root.addView(note)

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0.55f)
            setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        dialog.setCanceledOnTouchOutside(true)
        runCatching {
            dialog.show()
            UiMotion.animateOverlayEnter(cardWrapper, fromBottom = false)
        }
    }
}
