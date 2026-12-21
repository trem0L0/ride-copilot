package com.ridecopilot

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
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
        val actionColor = when (eval.verdict) {
            DecisionVerdict.ACCEPT -> Color.parseColor("#065F46")
            DecisionVerdict.MAYBE -> Color.parseColor("#92400E")
            DecisionVerdict.DECLINE -> Color.parseColor("#9F1239")
        }

        container.setBackgroundResource(bgRes)
        cardWrapper.findViewById<TextView>(R.id.tvOverlayHeadline).text = eval.headline

        val netPerKmR = (eval.netPerKm * 10.0).roundToInt() / 10.0
        val totalKmR = (eval.totalKm * 10.0).roundToInt() / 10.0
        cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricNet).text = "$currencySymbol${eval.netProfit.roundToInt()}"
        cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricPerKm).text = "$currencySymbol$netPerKmR"
        cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricThirdLabel).text = "DISTANCE"
        cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricThird).text = "$totalKmR km"
        cardWrapper.findViewById<TextView>(R.id.tvOverlaySubtitle).text =
            eval.subtitle.substringAfter("\n", eval.subtitle)

        cardWrapper.findViewById<Button>(R.id.btnLogOverlayRide).apply {
            setTextColor(actionColor)
            setOnClickListener {
                onLogClick?.invoke()
                dialog.dismiss()
            }
        }
        cardWrapper.findViewById<ImageButton>(R.id.btnCloseOverlay).setOnClickListener {
            dialog.dismiss()
        }
        cardWrapper.findViewById<ProgressBar>(R.id.progressOverlayCountdown).progress = 720
        root.addView(cardWrapper)

        val note = TextView(activity).apply {
            text = noteText
            setTextColor(Color.WHITE)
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
            setOnClickListener { dialog.dismiss() }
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
        dialog.show()
    }
}
