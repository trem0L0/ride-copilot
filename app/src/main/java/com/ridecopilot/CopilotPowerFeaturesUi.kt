package com.ridecopilot

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlin.math.roundToInt

/**
 * Modular UI controller that attaches:
 * 1. Dashboard Health + OEM Battery Playbook + Live Diagnostic + CSV Export card.
 * 2. Settings Destination-First Rules (Go-To zones, long-trip bypass, blocked pickup/drop zones,
 *    min/max fare, Boost/Saver toggle, payment filter, floating bubble toggle, OCR fallback toggle).
 */
class CopilotPowerFeaturesUi(
    private val activity: Activity,
    private val config: ConfigStore,
    private val onStateChanged: () -> Unit
) {
    private var tvDiagSummary: TextView? = null
    private var tvInstalledApps: TextView? = null
    private var btnPauseResume: Button? = null
    private var btnBatteryFix: Button? = null

    fun attachToDashboard(sectionDashboard: LinearLayout, anchorCard: View) {
        val idx = sectionDashboard.indexOfChild(anchorCard).let { if (it >= 0) it + 1 else sectionDashboard.childCount }
        val card = makeCard()

        card.addView(makeTitle("Health, OEM Survival & Export"))

        val diagTv = makeBody("").apply { setPadding(0, dp(4), 0, dp(4)) }
        tvDiagSummary = diagTv
        card.addView(diagTv)

        val appsTv = makeMuted("").apply { setPadding(0, 0, 0, dp(6)) }
        tvInstalledApps = appsTv
        card.addView(appsTv)

        val playbook = OemSetupHelper.getPlaybook()
        card.addView(makeMuted("${playbook.brandLabel} survival tips:\n${playbook.steps.joinToString("\n")}").apply {
            setPadding(0, 0, 0, dp(8))
        })

        val row1 = makeRow()
        val pauseBtn = makeButton("Pause 15m", Color.parseColor("#334155")) {
            if (config.isPausedNow()) {
                config.resumeFromPause()
                Toast.makeText(activity, "Copilot resumed", Toast.LENGTH_SHORT).show()
            } else {
                config.pauseForMinutes(15)
                Toast.makeText(activity, "Copilot paused for 15 min", Toast.LENGTH_SHORT).show()
            }
            BubbleService.sync(activity)
            refreshDashboardCard()
            onStateChanged()
        }
        btnPauseResume = pauseBtn
        row1.addView(pauseBtn)

        val battBtn = makeButton("Battery Fix", Color.parseColor("#D97706")) {
            OemSetupHelper.requestIgnoreBatteryOptimizations(activity)
        }
        btnBatteryFix = battBtn
        row1.addView(battBtn)
        card.addView(row1)

        val row2 = makeRow().apply { setPadding(0, dp(6), 0, 0) }
        if (playbook.hasAutostartShortcut) {
            row2.addView(makeButton("Autostart", Color.parseColor("#1D4ED8")) {
                OemSetupHelper.openAutostartSettings(activity)
            })
        }
        row2.addView(makeButton("Export CSV", Color.parseColor("#059669")) {
            exportHistoryCsv()
        })
        card.addView(row2)

        sectionDashboard.addView(card, idx)
        refreshDashboardCard()
    }

    fun refreshDashboardCard() {
        val report = OemSetupHelper.buildHealthReport(activity)
        tvDiagSummary?.text = report.diagnosticSummary
        tvInstalledApps?.text = if (report.installedDriverApps.isEmpty()) {
            "Detected apps: none"
        } else {
            "Detected apps: ${report.installedDriverApps.joinToString(", ")}"
        }
        btnPauseResume?.text = if (report.isPaused) {
            "Resume (${report.pauseRemainingMin}m)"
        } else {
            "Pause 15m"
        }
        btnBatteryFix?.visibility = if (report.batteryUnrestricted) View.GONE else View.VISIBLE
    }

    fun attachToSettings(sectionSettings: LinearLayout) {
        val card = makeCard()
        card.addView(makeTitle("Destination Zones, Smart Filters & Bubble"))
        card.addView(makeMuted("Read-only copilot rules — zero auto-clicking, 100% account-safe.").apply {
            setPadding(0, dp(2), 0, dp(8))
        })

        // Floating bubble & OCR switches
        val swBubble = makeSwitch("Floating status bubble (keeps app alive)", config.floatingBubbleEnabled) { checked ->
            config.floatingBubbleEnabled = checked
            BubbleService.sync(activity, forceShowBubble = checked)
            onStateChanged()
        }
        card.addView(swBubble)

        val swOcr = makeSwitch("ML Kit OCR fallback (Canvas/hidden cards)", config.ocrFallbackEnabled) { checked ->
            config.ocrFallbackEnabled = checked
        }
        card.addView(swOcr)

        val swBoost = makeSwitch("Accept Boost / Saver offers", config.acceptBoostOffers) { checked ->
            config.acceptBoostOffers = checked
        }
        card.addView(swBoost)

        // Go-To keywords
        card.addView(makeLabel("Go-To / Heading Home zones (comma-separated)"))
        card.addView(makeTextInput("e.g. Koramangala, Indiranagar, Airport", config.goToKeywords) {
            config.goToKeywords = it
            BubbleService.sync(activity)
        })

        // Go-To long trip bypass
        card.addView(makeLabel("Go-To long-trip bypass km (0 = off, any direction if trip ≥ km)"))
        card.addView(makeNumberInput("e.g. 12", config.goToAnyAfterKm) {
            config.goToAnyAfterKm = it
        })

        // Blocked zones
        card.addView(makeLabel("Blocked Pickup zones (comma-separated)"))
        card.addView(makeTextInput("e.g. Silk Board, Old Town", config.blockedPickupWords) {
            config.blockedPickupWords = it
        })

        card.addView(makeLabel("Blocked Drop zones (comma-separated)"))
        card.addView(makeTextInput("e.g. Outskirts, Airport", config.blockedDropWords) {
            config.blockedDropWords = it
        })

        // Min / Max fare row
        card.addView(makeLabel("Min / Max Fare (${config.currencySymbol}, 0 = no limit)"))
        val fareRow = makeRow()
        val etMinFare = makeNumberInput("Min fare", config.minFareAmount) { config.minFareAmount = it }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, dp(4), 0)
            }
        }
        val etMaxFare = makeNumberInput("Max fare", config.maxFareAmount) { config.maxFareAmount = it }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(4), 0, 0, 0)
            }
        }
        fareRow.addView(etMinFare)
        fareRow.addView(etMaxFare)
        card.addView(fareRow)

        // Payment filter row
        card.addView(makeLabel("Payment filter"))
        val payRow = makeRow()
        lateinit var bAll: Button
        lateinit var bCash: Button
        lateinit var bOnline: Button
        fun stylePayButtons() {
            val mode = config.paymentFilterMode
            setChipActive(bAll, mode == ConfigStore.PAYMENT_FILTER_ALL)
            setChipActive(bCash, mode == ConfigStore.PAYMENT_FILTER_CASH_ONLY)
            setChipActive(bOnline, mode == ConfigStore.PAYMENT_FILTER_ONLINE_ONLY)
        }
        bAll = makeButton("All", Color.parseColor("#334155")) {
            config.paymentFilterMode = ConfigStore.PAYMENT_FILTER_ALL
            stylePayButtons()
        }
        bCash = makeButton("Cash only", Color.parseColor("#334155")) {
            config.paymentFilterMode = ConfigStore.PAYMENT_FILTER_CASH_ONLY
            stylePayButtons()
        }
        bOnline = makeButton("Online/UPI", Color.parseColor("#334155")) {
            config.paymentFilterMode = ConfigStore.PAYMENT_FILTER_ONLINE_ONLY
            stylePayButtons()
        }
        payRow.addView(bAll)
        payRow.addView(bCash)
        payRow.addView(bOnline)
        stylePayButtons()
        card.addView(payRow)

        sectionSettings.addView(card, 1.coerceAtMost(sectionSettings.childCount))
    }

    private fun exportHistoryCsv() {
        runCatching {
            val file = RideHistoryStore(activity.applicationContext).exportCsvToFile(activity.applicationContext)
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Tafer Ride History CSV")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(Intent.createChooser(share, "Export ride history CSV"))
        }.onFailure { err ->
            Toast.makeText(activity, "CSV export failed: ${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun makeCard(): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(14).toFloat()
            setColor(Color.parseColor("#111827"))
            setStroke(dp(1), Color.parseColor("#1F2937"))
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(0, dp(10), 0, dp(10))
        }
    }

    private fun makeTitle(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun makeBody(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(Color.parseColor("#E2E8F0"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    }

    private fun makeMuted(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(Color.parseColor("#94A3B8"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
    }

    private fun makeLabel(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(Color.parseColor("#CBD5E1"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(0, dp(8), 0, dp(3))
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
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isChecked = initial
            setOnCheckedChangeListener { _, checked -> onChanged(checked) }
        }

    private fun makeTextInput(hintText: String, initial: String, onChanged: (String) -> Unit): EditText =
        EditText(activity).apply {
            hint = hintText
            setText(initial)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#1E293B"))
                setStroke(dp(1), Color.parseColor("#334155"))
            }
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
        }

    private fun makeButton(label: String, bgColor: Int, onClick: () -> Unit): Button = Button(activity).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        minHeight = 0
        minimumHeight = 0
        setPadding(dp(10), dp(8), dp(10), dp(8))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8).toFloat()
            setColor(bgColor)
        }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(dp(3), 0, dp(3), 0)
        }
        setOnClickListener { onClick() }
    }

    private fun setChipActive(btn: Button, active: Boolean) {
        btn.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8).toFloat()
            setColor(if (active) Color.parseColor("#059669") else Color.parseColor("#1E293B"))
            setStroke(dp(1), if (active) Color.parseColor("#10B981") else Color.parseColor("#334155"))
        }
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).roundToInt()
}
