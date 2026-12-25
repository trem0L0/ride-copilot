package com.ridecopilot

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlin.math.roundToInt

/**
 * Modular UI controller that attaches:
 * 1. Dashboard Device Health & collapsible OEM Survival card.
 * 2. Settings Destination-First Rules (Go-To zones, long-trip bypass, blocked pickup/drop zones,
 *    min/max fare, Boost/Saver toggle, payment filter, floating bubble toggle).
 */
class CopilotPowerFeaturesUi(
    private val activity: Activity,
    private val config: ConfigStore,
    private val onStateChanged: () -> Unit
) {
    private var dashboardHealthCard: LinearLayout? = null
    private var statusDot: View? = null
    private var tvStatusBadge: TextView? = null
    private var tvToggleDetails: TextView? = null
    private var detailsContainer: LinearLayout? = null
    private var tvDiagSummary: TextView? = null
    private var tvInstalledApps: TextView? = null
    private var btnBatteryFix: Button? = null
    private var detailsExpanded = false

    fun attachToDashboard(sectionDashboard: LinearLayout, anchorCard: View) {
        val idx = sectionDashboard.indexOfChild(anchorCard).let { if (it >= 0) it + 1 else sectionDashboard.childCount }
        val card = makeCard(topDp = 0, bottomDp = 12)
        dashboardHealthCard = card

        // Compact header row: status dot + "Device health" + status pill + "Details ▾"
        val headerRow = makeRow().apply {
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            minimumHeight = dp(40)
        }

        val dot = View(activity).apply {
            setBackgroundResource(R.drawable.bg_status_dot)
            layoutParams = LinearLayout.LayoutParams(dp(9), dp(9)).apply {
                marginEnd = dp(10)
            }
        }
        statusDot = dot
        headerRow.addView(dot)

        val title = TextView(activity).apply {
            text = "Device health"
            setTextColor(color(R.color.text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = font(R.font.plus_jakarta_sans_semibold)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        headerRow.addView(title)

        val badge = TextView(activity).apply {
            text = "Ready"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = font(R.font.plus_jakarta_sans_bold)
            setPadding(dp(10), dp(3), dp(10), dp(3))
            setBackgroundResource(R.drawable.bg_badge_green)
            setTextColor(color(R.color.verdict_green_text))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(10)
            }
        }
        tvStatusBadge = badge
        headerRow.addView(badge)

        val toggleTv = TextView(activity).apply {
            text = "Details ▸"
            setTextColor(color(R.color.text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = font(R.font.plus_jakarta_sans_medium)
        }
        tvToggleDetails = toggleTv
        headerRow.addView(toggleTv)

        card.addView(headerRow)

        // Actionable battery button stays immediately visible when restricted
        val battBtn = makePrimaryButton("Fix battery limit", isAccent = false) {
            OemSetupHelper.requestIgnoreBatteryOptimizations(activity)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }
        btnBatteryFix = battBtn
        card.addView(battBtn)

        // Collapsible diagnostic & OEM survival playbook
        val details = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(10), 0, 0)
        }
        detailsContainer = details

        val divider = View(activity).apply {
            setBackgroundColor(color(R.color.border_subtle))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1)
            ).apply {
                bottomMargin = dp(10)
            }
        }
        details.addView(divider)

        val diagTv = makeBody("").apply { setPadding(0, 0, 0, dp(4)) }
        tvDiagSummary = diagTv
        details.addView(diagTv)

        val appsTv = makeMuted("").apply { setPadding(0, 0, 0, dp(8)) }
        tvInstalledApps = appsTv
        details.addView(appsTv)

        val playbook = OemSetupHelper.getPlaybook()
        details.addView(makeMuted("${playbook.brandLabel} tips:\n${playbook.steps.joinToString("\n")}").apply {
            setLineSpacing(2f * activity.resources.displayMetrics.density, 1f)
            setPadding(0, 0, 0, if (playbook.hasAutostartShortcut) dp(10) else 0)
        })

        if (playbook.hasAutostartShortcut) {
            details.addView(makeSecondaryButton("Open autostart settings") {
                OemSetupHelper.openAutostartSettings(activity)
            })
        }

        card.addView(details)

        headerRow.setOnClickListener {
            detailsExpanded = !detailsExpanded
            toggleTv.text = if (detailsExpanded) "Details ▾" else "Details ▸"
            UiMotion.animateSectionToggle(details, detailsExpanded)
        }

        sectionDashboard.addView(card, idx)
        refreshDashboardCard()
    }

    fun refreshDashboardCard() {
        val report = OemSetupHelper.buildHealthReport(activity)
        val hasApps = report.installedDriverApps.isNotEmpty()
        val ok = report.batteryUnrestricted && hasApps

        dashboardHealthCard?.visibility = if (ok) View.GONE else View.VISIBLE
        if (ok) return

        tvDiagSummary?.text = report.diagnosticSummary
        tvInstalledApps?.text = if (!hasApps) {
            "Detected apps: none"
        } else {
            "Detected apps: ${report.installedDriverApps.joinToString(", ")}"
        }

        statusDot?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color(R.color.verdict_amber))
        }
        tvStatusBadge?.apply {
            text = when {
                !report.batteryUnrestricted -> "Action needed"
                else -> "No apps"
            }
            setBackgroundResource(R.drawable.bg_badge_amber)
            setTextColor(color(R.color.verdict_amber_text))
        }
        btnBatteryFix?.visibility = if (report.batteryUnrestricted) View.GONE else View.VISIBLE
    }

    fun attachToSettings(sectionSettings: LinearLayout) {
        val card = makeCard(topDp = 12, bottomDp = 0)
        card.addView(makeTitle("Destination zones & filters"))

        val swBubble = makeSwitch("Floating status bubble (keeps app alive)", config.floatingBubbleEnabled) { checked ->
            config.floatingBubbleEnabled = checked
            BubbleService.sync(activity, forceShowBubble = checked)
            onStateChanged()
        }
        card.addView(swBubble)

        val swBoost = makeSwitch("Accept Boost / Saver offers", config.acceptBoostOffers) { checked ->
            config.acceptBoostOffers = checked
        }
        card.addView(swBoost)

        card.addView(makeLabel("Go-To / Heading Home zones"))
        card.addView(makeTextInput("Koramangala, Indiranagar, Airport", config.goToKeywords) {
            config.goToKeywords = it
            BubbleService.sync(activity)
        })

        card.addView(makeLabel("Go-To long-trip bypass (km)"))
        card.addView(makeNumberInput("Off", config.goToAnyAfterKm) {
            config.goToAnyAfterKm = it
        })

        card.addView(makeLabel("Blocked pickup zones"))
        card.addView(makeTextInput("Silk Board, Old Town", config.blockedPickupWords) {
            config.blockedPickupWords = it
        })

        card.addView(makeLabel("Blocked drop zones"))
        card.addView(makeTextInput("Outskirts, Airport", config.blockedDropWords) {
            config.blockedDropWords = it
        })

        card.addView(makeLabel("Fare limits (${config.currencySymbol})"))
        val fareRow = makeRow()
        val etMinFare = makeNumberInput("No min", config.minFareAmount) { config.minFareAmount = it }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginEnd = dp(5)
            }
        }
        val etMaxFare = makeNumberInput("No max", config.maxFareAmount) { config.maxFareAmount = it }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginStart = dp(5)
            }
        }
        fareRow.addView(etMinFare)
        fareRow.addView(etMaxFare)
        card.addView(fareRow)

        card.addView(makeLabel("Payment filter"))
        val payTrack = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_pill_track)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
        }

        lateinit var bAll: Button
        lateinit var bCash: Button
        lateinit var bOnline: Button
        fun stylePayButtons() {
            val mode = config.paymentFilterMode
            setSegmentActive(bAll, mode == ConfigStore.PAYMENT_FILTER_ALL)
            setSegmentActive(bCash, mode == ConfigStore.PAYMENT_FILTER_CASH_ONLY)
            setSegmentActive(bOnline, mode == ConfigStore.PAYMENT_FILTER_ONLINE_ONLY)
        }
        bAll = makeSegmentButton("All") {
            config.paymentFilterMode = ConfigStore.PAYMENT_FILTER_ALL
            stylePayButtons()
        }
        bCash = makeSegmentButton("Cash only") {
            config.paymentFilterMode = ConfigStore.PAYMENT_FILTER_CASH_ONLY
            stylePayButtons()
        }
        bOnline = makeSegmentButton("Online / UPI") {
            config.paymentFilterMode = ConfigStore.PAYMENT_FILTER_ONLINE_ONLY
            stylePayButtons()
        }
        payTrack.addView(bAll)
        payTrack.addView(bCash)
        payTrack.addView(bOnline)
        stylePayButtons()
        card.addView(payTrack)

        sectionSettings.addView(card, 1.coerceAtMost(sectionSettings.childCount))
    }

    fun buildOemTipsCollapsible(): LinearLayout {
        val wrapper = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        val playbook = OemSetupHelper.getPlaybook()
        var expanded = false
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(8), 0, 0)
        }
        body.addView(makeMuted("${playbook.brandLabel}:\n${playbook.steps.joinToString("\n")}").apply {
            setLineSpacing(2f * activity.resources.displayMetrics.density, 1f)
            setPadding(0, 0, 0, if (playbook.hasAutostartShortcut) dp(10) else 0)
        })
        if (playbook.hasAutostartShortcut) {
            body.addView(makeSecondaryButton("Open autostart settings") {
                OemSetupHelper.openAutostartSettings(activity)
            })
        }
        val toggle = TextView(activity).apply {
            text = "Background battery tips (${playbook.brandLabel}) ▸"
            setTextColor(color(R.color.text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = font(R.font.plus_jakarta_sans_semibold)
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(44)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                expanded = !expanded
                text = "Background battery tips (${playbook.brandLabel}) ${if (expanded) "▾" else "▸"}"
                UiMotion.animateSectionToggle(body, expanded)
            }
        }
        wrapper.addView(toggle)
        wrapper.addView(body)
        return wrapper
    }

    private fun makeCard(topDp: Int = 12, bottomDp: Int = 0): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        setBackgroundResource(R.drawable.bg_card_white)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(topDp)
            bottomMargin = dp(bottomDp)
        }
    }

    private fun makeTitle(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(color(R.color.text_primary))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        typeface = font(R.font.plus_jakarta_sans_bold)
        letterSpacing = -0.015f
        setPadding(0, 0, 0, dp(6))
    }

    private fun makeBody(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(color(R.color.text_primary))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = font(R.font.plus_jakarta_sans_regular)
    }

    private fun makeMuted(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(color(R.color.text_secondary))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = font(R.font.plus_jakarta_sans_regular)
    }

    private fun makeLabel(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(color(R.color.text_secondary))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = font(R.font.plus_jakarta_sans_medium)
        setPadding(0, dp(10), 0, dp(4))
    }

    private fun makeRow(): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }

    private fun makeSwitch(label: String, initial: Boolean, onChanged: (Boolean) -> Unit): SwitchMaterial =
        SwitchMaterial(activity).apply {
            text = label
            setTextColor(color(R.color.text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = font(R.font.plus_jakarta_sans_medium)
            minHeight = dp(48)
            isUseMaterialThemeColors = false
            trackTintList = ContextCompat.getColorStateList(activity, R.color.switch_standard_track)
            thumbTintList = ContextCompat.getColorStateList(activity, R.color.switch_standard_thumb)
            isChecked = initial
            setOnCheckedChangeListener { _, checked -> onChanged(checked) }
        }

    private fun makeTextInput(hintText: String, initial: String, onChanged: (String) -> Unit): EditText =
        EditText(activity).apply {
            hint = hintText
            setText(initial)
            setTextColor(color(R.color.text_primary))
            setHintTextColor(color(R.color.text_muted))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = font(R.font.plus_jakarta_sans_regular)
            minHeight = dp(48)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundResource(R.drawable.bg_input_clean)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            )
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    onChanged(s?.toString()?.trim().orEmpty())
                }
            })
        }

    private fun makeNumberInput(hintText: String, initial: Double, onChanged: (Double) -> Unit): EditText =
        makeTextInput(hintText, if (initial > 0.0) initial.toString().removeSuffix(".0") else "") { raw ->
            onChanged(raw.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0)
        }.apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            fontFeatureSettings = "tnum"
        }

    private fun makePrimaryButton(label: String, isAccent: Boolean, onClick: () -> Unit): Button = Button(activity).apply {
        text = label
        isAllCaps = false
        setTextColor(color(if (isAccent) R.color.verdict_green_text else R.color.on_primary))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = font(R.font.plus_jakarta_sans_semibold)
        minHeight = dp(48)
        minimumHeight = dp(48)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10).toFloat()
            setColor(color(if (isAccent) R.color.verdict_green_bg else R.color.primary))
            if (isAccent) setStroke(dp(1), color(R.color.verdict_green_stroke))
        }
        stateListAnimator = null
        elevation = 0f
        UiMotion.attachPressScale(this)
        setOnClickListener { onClick() }
    }

    private fun makeSecondaryButton(label: String, onClick: () -> Unit): Button = Button(activity).apply {
        text = label
        isAllCaps = false
        setTextColor(color(R.color.btn_secondary_ink))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        typeface = font(R.font.plus_jakarta_sans_semibold)
        minHeight = dp(48)
        minimumHeight = dp(48)
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10).toFloat()
            setColor(color(R.color.btn_secondary_bg))
            setStroke(dp(1), color(R.color.border_subtle))
        }
        stateListAnimator = null
        elevation = 0f
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        UiMotion.attachPressScale(this)
        setOnClickListener { onClick() }
    }

    private fun makeSegmentButton(label: String, onClick: () -> Unit): Button = Button(activity).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = font(R.font.plus_jakarta_sans_semibold)
        minWidth = 0
        minimumWidth = 0
        minHeight = dp(44)
        minimumHeight = dp(44)
        setPadding(dp(6), dp(8), dp(6), dp(8))
        stateListAnimator = null
        elevation = 0f
        layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
        setOnClickListener { onClick() }
    }

    private fun setSegmentActive(btn: Button, active: Boolean) {
        if (active) {
            btn.setBackgroundResource(R.drawable.bg_pill_active)
            btn.setTextColor(color(R.color.on_primary))
        } else {
            btn.setBackgroundColor(Color.TRANSPARENT)
            btn.setTextColor(color(R.color.text_primary))
        }
    }

    private fun color(resId: Int): Int = ContextCompat.getColor(activity, resId)

    private fun font(resId: Int) = ResourcesCompat.getFont(activity, resId)

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).roundToInt()
}
