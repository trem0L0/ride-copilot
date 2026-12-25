package com.ridecopilot

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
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
        expandedLimit: Int = 10,
        onShowMore: () -> Unit = {},
        onRefresh: () -> Unit
    ) {
        container.removeAllViews()
        val density = context.resources.displayMetrics.density
        val padH = (16 * density).toInt()
        val padV = (14 * density).toInt()
        val fontBold = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans_bold)
        val fontSemiBold = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans_semibold)
        val fontRegular = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans_regular)
        val fontExtraBold = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans_extrabold)

        if (filteredEntries.isEmpty()) {
            val emptyCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundResource(R.drawable.bg_card_white)
                setPadding((24 * density).toInt(), (32 * density).toInt(), (24 * density).toInt(), (32 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            emptyCard.addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_radar_empty)
                contentDescription = null
                layoutParams = LinearLayout.LayoutParams((42 * density).toInt(), (42 * density).toInt()).apply {
                    bottomMargin = (12 * density).toInt()
                }
            })
            emptyCard.addView(TextView(context).apply {
                text = if (allEntriesEmpty) AppStrings.emptyTitle(lang) else "No offers match this filter"
                textSize = 15.5f
                typeface = fontBold
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                setPadding(0, 0, 0, (4 * density).toInt())
            })
            emptyCard.addView(TextView(context).apply {
                text = if (allEntriesEmpty) AppStrings.emptySubtitle(lang) else "Switch back to 'All' to see every tracked offer."
                textSize = 13f
                typeface = fontRegular
                gravity = Gravity.CENTER
                setLineSpacing(3f * density, 1f)
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            })
            container.addView(emptyCard)
            return
        }

        val appCtx = context.applicationContext
        val cardGap = (8 * density).toInt()
        val shownEntries = filteredEntries.take(expandedLimit)
        val remaining = filteredEntries.size - shownEntries.size

        for (entry in shownEntries) {
            val (badgeBgRes, accentColorRes) = when (entry.verdict) {
                "ACCEPT" -> R.drawable.bg_badge_green to R.color.verdict_green_text
                "MAYBE" -> R.drawable.bg_badge_amber to R.color.verdict_amber_text
                else -> R.drawable.bg_badge_red to R.color.verdict_red_text
            }
            val accentColor = ContextCompat.getColor(context, accentColorRes)

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(padH, padV, padH, padV)
                setBackgroundResource(R.drawable.bg_card_white)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = cardGap
                }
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
            pillRow.addView(TextView(context).apply {
                text = verdictBadge
                textSize = 11.5f
                typeface = fontBold
                setTextColor(accentColor)
                setBackgroundResource(badgeBgRes)
                setPadding((9 * density).toInt(), (3 * density).toInt(), (9 * density).toInt(), (3 * density).toInt())
            })
            pillRow.addView(TextView(context).apply {
                text = entry.platform
                textSize = 13.5f
                typeface = fontSemiBold
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                setPadding((8 * density).toInt(), 0, 0, 0)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            pillRow.addView(TextView(context).apply {
                text = timeStr
                textSize = 12f
                typeface = fontRegular
                fontFeatureSettings = "tnum"
                setTextColor(ContextCompat.getColor(context, R.color.text_muted))
                setPadding((8 * density).toInt(), 0, 0, 0)
            })

            val netKmR = (entry.netPerKm * 10.0).roundToInt() / 10.0
            val kmR = (entry.totalKm * 10.0).roundToInt() / 10.0

            val metricRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (8 * density).toInt(), 0, 0)
            }
            metricRow.addView(TextView(context).apply {
                text = "Net ${entry.currencySymbol}${entry.netProfit.roundToInt()}"
                textSize = 17f
                letterSpacing = -0.015f
                fontFeatureSettings = "tnum"
                typeface = fontBold
                setTextColor(accentColor)
            })
            metricRow.addView(TextView(context).apply {
                text = "${entry.currencySymbol}$netKmR/km"
                textSize = 12.5f
                fontFeatureSettings = "tnum"
                typeface = fontSemiBold
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                setPadding((10 * density).toInt(), 0, 0, 0)
            })
            metricRow.addView(TextView(context).apply {
                text = "$kmR km"
                textSize = 12.5f
                fontFeatureSettings = "tnum"
                typeface = fontRegular
                setTextColor(ContextCompat.getColor(context, R.color.text_muted))
                setPadding((10 * density).toInt(), 0, 0, 0)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })

            metaCol.addView(pillRow)
            metaCol.addView(metricRow)

            val btnLogToggle = Button(context).apply {
                text = AppStrings.loggedBtnLabel(lang, entry.accepted)
                isAllCaps = false
                textSize = 12f
                typeface = fontSemiBold
                setPadding((14 * density).toInt(), (8 * density).toInt(), (14 * density).toInt(), (8 * density).toInt())
                minWidth = 0
                minimumWidth = 0
                minHeight = (44 * density).toInt()
                minimumHeight = (44 * density).toInt()
                stateListAnimator = null
                elevation = 0f
                if (entry.accepted) {
                    setBackgroundResource(R.drawable.bg_chip_selected)
                    setTextColor(ContextCompat.getColor(context, R.color.on_primary))
                } else {
                    setBackgroundResource(R.drawable.bg_chip_unselected)
                    setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (44 * density).toInt()
                ).apply { marginStart = (10 * density).toInt() }
                UiMotion.attachPressScale(this)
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
            card.addView(headerRow)

            val routeSummary = if (entry.pickupLocation.isNotBlank() || entry.dropLocation.isNotBlank()) {
                "${entry.pickupLocation.ifBlank { "Pickup" }} → ${entry.dropLocation.ifBlank { "Drop" }}"
            } else ""
            val mapsLine = if (entry.mapsDestination.isNotBlank()) {
                val distPart = entry.destToPickupKm?.let { " (${(it * 10.0).roundToInt() / 10.0} km away)" } ?: ""
                "Maps: ${entry.mapsDestination}$distPart"
            } else ""
            val grossLine = buildString {
                append("Gross ${entry.currencySymbol}${entry.grossFare.roundToInt()}")
                if (!entry.bannerShown) {
                    append("  (")
                    append(AppStrings.alertBadge(lang, false))
                    append(")")
                }
            }
            val footerParts = buildList {
                add(grossLine)
                if (routeSummary.isNotBlank()) add(routeSummary)
                if (mapsLine.isNotBlank()) add(mapsLine)
                entry.filterNote.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            card.addView(TextView(context).apply {
                text = footerParts.joinToString("\n")
                textSize = 12f
                typeface = fontRegular
                fontFeatureSettings = "tnum"
                maxLines = 4
                ellipsize = TextUtils.TruncateAt.END
                setLineSpacing(3f * density, 1f)
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                setPadding(0, (10 * density).toInt(), 0, 0)
            })
            container.addView(card)
        }

        if (remaining > 0) {
            container.addView(Button(context).apply {
                text = "Show more ($remaining remaining)"
                isAllCaps = false
                textSize = 13f
                typeface = fontSemiBold
                minHeight = (44 * density).toInt()
                minimumHeight = (44 * density).toInt()
                stateListAnimator = null
                elevation = 0f
                setBackgroundResource(R.drawable.bg_chip_unselected)
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (44 * density).toInt()
                ).apply {
                    topMargin = (4 * density).toInt()
                }
                UiMotion.attachPressScale(this)
                setOnClickListener { onShowMore() }
            })
        }
    }
}
