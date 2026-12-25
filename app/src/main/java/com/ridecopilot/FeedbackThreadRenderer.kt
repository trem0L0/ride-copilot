package com.ridecopilot

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat

/**
 * Renders the feedback / team reply thread bubbles on the Feedback tab.
 */
object FeedbackThreadRenderer {

    fun render(
        context: Context,
        container: LinearLayout,
        thread: List<ThreadMessageItem>,
        lang: String
    ) {
        container.removeAllViews()
        val density = context.resources.displayMetrics.density
        val fontBold = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans_bold)
        val fontRegular = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans_regular)
        val fontMedium = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans_medium)

        if (thread.isEmpty()) {
            val emptyCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundResource(R.drawable.bg_card_white)
                setPadding((24 * density).toInt(), (28 * density).toInt(), (24 * density).toInt(), (28 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            emptyCard.addView(TextView(context).apply {
                text = "No messages yet"
                textSize = 15f
                typeface = fontBold
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                setPadding(0, 0, 0, (4 * density).toInt())
            })
            emptyCard.addView(TextView(context).apply {
                text = "Send a note below to report a bug, ask a question, or share an idea. Replies appear here."
                textSize = 13f
                typeface = fontRegular
                gravity = Gravity.CENTER
                setLineSpacing(2.5f * density, 1f)
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            })
            container.addView(emptyCard)
            return
        }

        val padH = (15 * density).toInt()
        val padV = (13 * density).toInt()
        val sideIndent = (28 * density).toInt()
        val gap = (10 * density).toInt()

        for (item in thread) {
            val bubble = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(padH, padV, padH, padV)
                setBackgroundResource(if (item.fromTeam) R.drawable.bg_card_white else R.drawable.bg_card_indigo_soft)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = gap
                    marginStart = if (item.fromTeam) 0 else sideIndent
                    marginEnd = if (item.fromTeam) sideIndent else 0
                }
            }

            val catLabel = when (item.category) {
                "BUG" -> AppStrings.feedbackCatBug(lang)
                "QUESTION" -> AppStrings.feedbackCatQuestion(lang)
                "PARSE_ISSUE" -> AppStrings.feedbackCatParse(lang)
                "IDEA" -> AppStrings.feedbackCatIdea(lang)
                else -> ""
            }
            val metaRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            metaRow.addView(TextView(context).apply {
                text = item.author
                textSize = 12.5f
                typeface = fontBold
                setTextColor(
                    ContextCompat.getColor(
                        context,
                        if (item.fromTeam) R.color.accent else R.color.text_primary
                    )
                )
            })
            if (catLabel.isNotBlank()) {
                metaRow.addView(TextView(context).apply {
                    text = catLabel
                    textSize = 11.5f
                    typeface = fontMedium
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                    setPadding((8 * density).toInt(), 0, 0, 0)
                })
            }
            bubble.addView(metaRow)
            bubble.addView(TextView(context).apply {
                text = item.body
                textSize = 14f
                typeface = fontRegular
                setLineSpacing(3f * density, 1f)
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                setPadding(0, (5 * density).toInt(), 0, 0)
            })
            if (item.statusLabel.isNotBlank()) {
                bubble.addView(TextView(context).apply {
                    text = item.statusLabel
                    textSize = 11.5f
                    typeface = fontMedium
                    setTextColor(ContextCompat.getColor(context, R.color.text_muted))
                    setPadding(0, (6 * density).toInt(), 0, 0)
                })
            }
            container.addView(bubble)
        }
    }
}
