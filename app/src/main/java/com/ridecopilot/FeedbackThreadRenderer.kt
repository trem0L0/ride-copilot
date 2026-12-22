package com.ridecopilot

import android.content.Context
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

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
        val pad = (13 * density).toInt()
        val sideIndent = (28 * density).toInt()
        val gap = (8 * density).toInt()

        for (item in thread) {
            val bubble = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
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

            val catTag = when (item.category) {
                "BUG" -> " · ${AppStrings.feedbackCatBug(lang)}"
                "QUESTION" -> " · ${AppStrings.feedbackCatQuestion(lang)}"
                "PARSE_ISSUE" -> " · ${AppStrings.feedbackCatParse(lang)}"
                "IDEA" -> " · ${AppStrings.feedbackCatIdea(lang)}"
                else -> ""
            }
            bubble.addView(TextView(context).apply {
                text = "${item.author}$catTag"
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(
                    ContextCompat.getColor(
                        context,
                        if (item.fromTeam) R.color.accent else R.color.text_primary
                    )
                )
            })
            bubble.addView(TextView(context).apply {
                text = item.body
                textSize = 13.5f
                setLineSpacing(2.5f * density, 1f)
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                setPadding(0, (4 * density).toInt(), 0, 0)
            })
            if (item.statusLabel.isNotBlank()) {
                bubble.addView(TextView(context).apply {
                    text = item.statusLabel
                    textSize = 11f
                    setTextColor(ContextCompat.getColor(context, R.color.text_muted))
                    setPadding(0, (5 * density).toInt(), 0, 0)
                })
            }
            container.addView(bubble)
        }
    }
}
