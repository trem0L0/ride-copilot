package com.ridecopilot

import android.content.Context
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

/**
 * Renders the live ride offer feed cards on the Dashboard tab.
 */
object DashboardFeedRenderer {

    fun render(
        context: Context,
        container: LinearLayout,
        allEntriesEmpty: Boolean,
        filteredEntries: List<RideLogEntry>,
        lang: String,
        historyStore: RideHistoryStore,
        onRefresh: () -> Unit
    ) {
        container.removeAllViews()
        val density = context.resources.displayMetrics.density
        val pad = (13 * density).toInt()

        if (filteredEntries.isEmpty()) {
            val emptyCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundResource(R.drawable.bg_card_white)
                setPadding((18 * density).toInt(), (24 * density).toInt(), (18 * density).toInt(), (24 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            emptyCard.addView(TextView(context).apply {
                text = if (allEntriesEmpty) AppStrings.emptyTitle(lang) else "No offers match this filter"
                textSize = 15f
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, 0, 0, (6 * density).toInt())
            })
            emptyCard.addView(TextView(context).apply {
                text = if (allEntriesEmpty) AppStrings.emptySubtitle(lang) else "Switch back to 'All' to see every tracked offer."
                textSize = 12.5f
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            })
            container.addView(emptyCard)
            return
        }

        val appCtx = context.applicationContext
        for (entry in filteredEntries.take(25)) {
            val bgRes = when (entry.verdict) {
                "ACCEPT" -> R.drawable.bg_offer_accent_green
                "MAYBE" -> R.drawable.bg_offer_accent_amber
                else -> R.drawable.bg_offer_accent_red
            }
            val swatchColor = ContextCompat.getColor(
                context,
                when (entry.verdict) {
                    "ACCEPT" -> R.color.verdict_green
                    "MAYBE" -> R.color.verdict_amber
                    else -> R.color.verdict_red
                }
            )
            val accentColor = ContextCompat.getColor(
                context,
                when (entry.verdict) {
                    "ACCEPT" -> R.color.verdict_green_text
                    "MAYBE" -> R.color.verdict_amber_text
                    else -> R.color.verdict_red_text
                }
            )
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((14 * density).toInt(), pad, pad, pad)
                setBackgroundResource(bgRes)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val verdictBadge = AppStrings.verdictBadge(lang, entry.verdict)
            val timeStr = RideHistoryStore.formatTime(entry.timestampMs)

            val metaCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val pillRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            pillRow.addView(View(context).apply {
                setBackgroundColor(swatchColor)
                val sz = (10 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = (8 * density).toInt() }
            })
            pillRow.addView(TextView(context).apply {
                text = "$verdictBadge  ${entry.platform}  $timeStr"
                textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                setTypeface(null, android.graphics.Typeface.BOLD)
            })

            val netKmR = (entry.netPerKm * 10.0).roundToInt() / 10.0
            val kmR = (entry.totalKm * 10.0).roundToInt() / 10.0
            metaCol.addView(pillRow)
            metaCol.addView(TextView(context).apply {
                text = "Net ${entry.currencySymbol}${entry.netProfit.roundToInt()}   ${entry.currencySymbol}$netKmR/km   $kmR km"
                textSize = 13.5f
                fontFeatureSettings = "tnum"
                setTextColor(accentColor)
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, (5 * density).toInt(), 0, 0)
            })

            val btnLogToggle = Button(context).apply {
                text = AppStrings.loggedBtnLabel(lang, entry.accepted)
                isAllCaps = false
                textSize = 11.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding((12 * density).toInt(), (8 * density).toInt(), (12 * density).toInt(), (8 * density).toInt())
                minWidth = 0
                minimumWidth = 0
                minHeight = (44 * density).toInt()
                minimumHeight = (44 * density).toInt()
                if (entry.accepted) {
                    setBackgroundResource(R.drawable.bg_chip_selected)
                    setTextColor(ContextCompat.getColor(context, R.color.on_primary))
                } else {
                    setBackgroundResource(R.drawable.bg_chip_unselected)
                    setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = (8 * density).toInt() }
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    historyStore.toggleAccepted(entry.id)
                    RemoteLogUploader.sendUserActionEvent(
                        appCtx,
                        "RideLoggedFromDashboard",
                        mapOf(
                            "entry_id" to entry.id,
                            "accepted" to !entry.accepted,
                            "verdict" to entry.verdict,
                            "platform" to entry.platform,
                            "net_profit" to entry.netProfit
                        )
                    )
                    onRefresh()
                }
            }
            headerRow.addView(metaCol)
            headerRow.addView(btnLogToggle)

            val routeSummary = if (entry.pickupLocation.isNotBlank() || entry.dropLocation.isNotBlank()) {
                "${entry.pickupLocation.ifBlank { "Pickup" }} → ${entry.dropLocation.ifBlank { "Drop" }}"
            } else ""
            val mapsLine = if (entry.mapsDestination.isNotBlank()) {
                val distPart = entry.destToPickupKm?.let { " (${(it * 10.0).roundToInt() / 10.0} km away)" } ?: ""
                "Maps: ${entry.mapsDestination}$distPart"
            } else ""
            val footerParts = buildList {
                add("Gross ${entry.currencySymbol}${entry.grossFare.roundToInt()}")
                if (routeSummary.isNotBlank()) add(routeSummary)
                if (mapsLine.isNotBlank()) add(mapsLine)
                add(AppStrings.alertBadge(lang, entry.bannerShown))
                entry.filterNote.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            card.addView(headerRow)
            card.addView(TextView(context).apply {
                text = footerParts.joinToString("\n")
                textSize = 12f
                setLineSpacing(2.5f * density, 1f)
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                setPadding(0, (8 * density).toInt(), 0, 0)
            })
            container.addView(card)
        }
    }
}
