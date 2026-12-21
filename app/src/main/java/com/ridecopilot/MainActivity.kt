package com.ridecopilot

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var config: ConfigStore
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var historyStore: RideHistoryStore

    private lateinit var btnHeroToggle: Button
    private lateinit var btnTabDashboard: Button
    private lateinit var btnTabSettings: Button
    private lateinit var btnTabBilling: Button
    private lateinit var sectionDashboard: LinearLayout
    private lateinit var sectionSettings: LinearLayout
    private lateinit var sectionBilling: LinearLayout

    private lateinit var tvKpiNetToday: TextView
    private lateinit var tvKpiAvgNetKm: TextView
    private lateinit var tvKpiAcceptedRides: TextView
    private lateinit var tvKpiOffersSeen: TextView
    private lateinit var tvRevenueBreakdown: TextView
    private lateinit var tvPlatformBreakdown: TextView
    private lateinit var llRideHistoryList: LinearLayout

    private lateinit var btnFilterAll: Button
    private lateinit var btnFilterAccept: Button
    private lateinit var btnFilterMaybe: Button
    private lateinit var btnFilterDecline: Button
    private lateinit var btnFilterLogged: Button
    private var activeFeedFilter = "ALL"
    private var lastDashboardSignature = ""
    private var reloadFieldsOnResume = false

    private lateinit var switchCopilot: SwitchMaterial
    private lateinit var switchSoundChimes: SwitchMaterial
    private lateinit var switchDebug: SwitchMaterial
    private lateinit var btnAlertAll: Button
    private lateinit var btnAlertGoodOnly: Button
    private lateinit var btnAlertGreenOnly: Button
    private lateinit var tvAlertFilterDesc: TextView

    private lateinit var tvNotifStatus: TextView
    private lateinit var tvNotifPill: TextView
    private lateinit var tvA11yStatus: TextView
    private lateinit var tvA11yPill: TextView
    private lateinit var tvOverlayStatus: TextView
    private lateinit var tvOverlayPill: TextView
    private lateinit var tvLocationStatus: TextView
    private lateinit var tvLocationPill: TextView

    private lateinit var tvRemoteConfigVersion: TextView
    private lateinit var tvDriverProfileBanner: TextView
    private lateinit var tvSettingsProfileSummary: TextView
    private lateinit var cardAnnouncement: LinearLayout
    private lateinit var tvAnnouncementTitle: TextView
    private lateinit var tvAnnouncementBody: TextView
    private lateinit var btnAnnouncementCta: Button
    private lateinit var btnDismissAnnouncement: Button
    private lateinit var cardLiveStatus: LinearLayout
    private lateinit var tvLiveStatusTitle: TextView
    private lateinit var tvLiveMapsDest: TextView
    private lateinit var tvLiveFilterRule: TextView
    private lateinit var btnFixSetup: Button

    private val liveRefreshHandler = Handler(Looper.getMainLooper())
    private val liveRefreshRunnable = object : Runnable {
        override fun run() {
            refreshStatuses()
            liveRefreshHandler.postDelayed(this, 2_000L)
        }
    }

    private lateinit var etTesterAlias: EditText
    private lateinit var etLogWebhook: EditText
    private lateinit var etRemoteConfigUrl: EditText
    private lateinit var etTargetDest: EditText
    private lateinit var etCurrency: EditText
    private lateinit var etFuelCost: EditText
    private lateinit var etCommission: EditText
    private lateinit var etMinNetKm: EditText
    private lateinit var etMaxDetour: EditText
    private lateinit var etMinNetHour: EditText
    private lateinit var etMaxPickupKm: EditText
    private lateinit var etMaxTripKm: EditText
    private lateinit var etMaxDurationMin: EditText
    private lateinit var etMaxExtraTargetMin: EditText
    private lateinit var etTomTomApiKey: EditText
    private lateinit var tvProfitCalcPreview: TextView

    private lateinit var tvSubscriptionStatus: TextView
    private lateinit var tvPlanSummary: TextView
    private lateinit var btnPlanMonthly: Button
    private lateinit var btnPlanYearly: Button
    private lateinit var etPromoCode: EditText
    private lateinit var tvPromoFeedback: TextView
    private lateinit var btnPayNow: Button
    private lateinit var etPaymentUtr: EditText
    private lateinit var tvBetaPromoHint: TextView
    private lateinit var tvLastDecision: TextView
    private lateinit var tvDebugLogs: TextView
    private var selectedPlanYearly = false

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshStatuses() }

    private val profileEditLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        reloadFieldsOnResume = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        config = ConfigStore(applicationContext)
        if (!config.onboardingCompleted) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        setContentView(R.layout.activity_main)

        historyStore = RideHistoryStore(applicationContext)
        btnHeroToggle = findViewById(R.id.btnHeroToggle)
        btnTabDashboard = findViewById(R.id.btnTabDashboard)
        btnTabSettings = findViewById(R.id.btnTabSettings)
        btnTabBilling = findViewById(R.id.btnTabBilling)
        sectionDashboard = findViewById(R.id.sectionDashboard)
        sectionSettings = findViewById(R.id.sectionSettings)
        sectionBilling = findViewById(R.id.sectionBilling)

        tvKpiNetToday = findViewById(R.id.tvKpiNetToday)
        tvKpiAvgNetKm = findViewById(R.id.tvKpiAvgNetKm)
        tvKpiAcceptedRides = findViewById(R.id.tvKpiAcceptedRides)
        tvKpiOffersSeen = findViewById(R.id.tvKpiOffersSeen)
        tvRevenueBreakdown = findViewById(R.id.tvRevenueBreakdown)
        tvPlatformBreakdown = findViewById(R.id.tvPlatformBreakdown)
        llRideHistoryList = findViewById(R.id.llRideHistoryList)

        btnFilterAll = findViewById(R.id.btnFilterAll)
        btnFilterAccept = findViewById(R.id.btnFilterAccept)
        btnFilterMaybe = findViewById(R.id.btnFilterMaybe)
        btnFilterDecline = findViewById(R.id.btnFilterDecline)
        btnFilterLogged = findViewById(R.id.btnFilterLogged)

        btnHeroToggle.setOnClickListener {
            config.copilotEnabled = !config.copilotEnabled
            switchCopilot.isChecked = config.copilotEnabled
            refreshStatuses()
        }

        btnTabDashboard.setOnClickListener { selectTab("dashboard") }
        btnTabSettings.setOnClickListener { selectTab("settings") }
        btnTabBilling.setOnClickListener { selectTab("billing") }

        btnFilterAll.setOnClickListener { setFeedFilter("ALL") }
        btnFilterAccept.setOnClickListener { setFeedFilter("ACCEPT") }
        btnFilterMaybe.setOnClickListener { setFeedFilter("MAYBE") }
        btnFilterDecline.setOnClickListener { setFeedFilter("DECLINE") }
        btnFilterLogged.setOnClickListener { setFeedFilter("LOGGED") }

        findViewById<Button>(R.id.btnDashSimGreen).setOnClickListener {
            simulateOffer(
                ParsedRideOffer(
                    platform = "Rapido",
                    fareAmount = 260.0,
                    currencySymbol = config.currencySymbol,
                    pickupKm = 0.4,
                    tripKm = 8.2,
                    pickupLocation = "Indiranagar",
                    dropLocation = config.targetDestination.ifBlank { "Koramangala" },
                    durationMin = 22
                ),
                scenario = "GREEN"
            )
        }
        findViewById<Button>(R.id.btnDashSimOrange).setOnClickListener {
            simulateOffer(
                ParsedRideOffer(
                    platform = "Ola",
                    fareAmount = 148.0,
                    currencySymbol = config.currencySymbol,
                    pickupKm = 1.4,
                    tripKm = 6.8,
                    pickupLocation = "HSR Layout",
                    dropLocation = "BTM Layout",
                    durationMin = 24
                ),
                scenario = "ORANGE"
            )
        }
        findViewById<Button>(R.id.btnDashSimRed).setOnClickListener {
            simulateOffer(
                ParsedRideOffer(
                    platform = "Uber",
                    fareAmount = 115.0,
                    currencySymbol = config.currencySymbol,
                    pickupKm = 2.4,
                    tripKm = 7.6,
                    pickupLocation = "MG Road",
                    dropLocation = "Yelahanka",
                    durationMin = 38
                ),
                scenario = "RED"
            )
        }

        findViewById<Button>(R.id.btnClearHistory).setOnClickListener {
            historyStore.clearAll()
            lastDashboardSignature = ""
            refreshDashboardUi(force = true)
            Toast.makeText(this, "Ride history cleared", Toast.LENGTH_SHORT).show()
        }

        switchCopilot = findViewById(R.id.switchCopilot)
        switchSoundChimes = findViewById(R.id.switchSoundChimes)
        switchDebug = findViewById(R.id.switchDebug)
        btnAlertAll = findViewById(R.id.btnAlertAll)
        btnAlertGoodOnly = findViewById(R.id.btnAlertGoodOnly)
        btnAlertGreenOnly = findViewById(R.id.btnAlertGreenOnly)
        tvAlertFilterDesc = findViewById(R.id.tvAlertFilterDesc)

        tvNotifStatus = findViewById(R.id.tvNotifStatus)
        tvNotifPill = findViewById(R.id.tvNotifPill)
        tvA11yStatus = findViewById(R.id.tvA11yStatus)
        tvA11yPill = findViewById(R.id.tvA11yPill)
        tvOverlayStatus = findViewById(R.id.tvOverlayStatus)
        tvOverlayPill = findViewById(R.id.tvOverlayPill)
        tvLocationStatus = findViewById(R.id.tvLocationStatus)
        tvLocationPill = findViewById(R.id.tvLocationPill)

        tvRemoteConfigVersion = findViewById(R.id.tvRemoteConfigVersion)
        tvDriverProfileBanner = findViewById(R.id.tvDriverProfileBanner)
        tvSettingsProfileSummary = findViewById(R.id.tvSettingsProfileSummary)
        cardAnnouncement = findViewById(R.id.cardAnnouncement)
        tvAnnouncementTitle = findViewById(R.id.tvAnnouncementTitle)
        tvAnnouncementBody = findViewById(R.id.tvAnnouncementBody)
        btnAnnouncementCta = findViewById(R.id.btnAnnouncementCta)
        btnDismissAnnouncement = findViewById(R.id.btnDismissAnnouncement)
        cardLiveStatus = findViewById(R.id.cardLiveStatus)
        tvLiveStatusTitle = findViewById(R.id.tvLiveStatusTitle)
        tvLiveMapsDest = findViewById(R.id.tvLiveMapsDest)
        tvLiveFilterRule = findViewById(R.id.tvLiveFilterRule)
        btnFixSetup = findViewById(R.id.btnFixSetup)

        val sectionAdvancedDev = findViewById<LinearLayout>(R.id.sectionAdvancedDev)
        val btnToggleAdvancedDev = findViewById<Button>(R.id.btnToggleAdvancedDev)
        btnToggleAdvancedDev.setOnClickListener {
            val showing = sectionAdvancedDev.visibility == View.VISIBLE
            sectionAdvancedDev.visibility = if (showing) View.GONE else View.VISIBLE
            btnToggleAdvancedDev.text = if (showing) {
                "Advanced / Developer Options ▸"
            } else {
                "Advanced / Developer Options ▾"
            }
        }
        btnFixSetup.setOnClickListener {
            val intent = Intent(this, OnboardingActivity::class.java)
            intent.putExtra(OnboardingActivity.EXTRA_EDIT_MODE, true)
            intent.putExtra(OnboardingActivity.EXTRA_START_STEP, 3)
            profileEditLauncher.launch(intent)
        }

        val spinnerAppLang = findViewById<Spinner>(R.id.spinnerAppLanguage)
        val mainLangLabels = AppStrings.SUPPORTED_LANGUAGES.map { it.label }
        val mainLangAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, mainLangLabels)
        mainLangAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerAppLang.adapter = mainLangAdapter
        spinnerAppLang.setSelection(AppStrings.indexOfLang(config.appLanguage), false)
        spinnerAppLang.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val chosen = AppStrings.SUPPORTED_LANGUAGES.getOrNull(pos)?.code ?: "en"
                if (chosen != config.appLanguage) {
                    config.appLanguage = chosen
                    lastDashboardSignature = ""
                    refreshStatuses()
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        findViewById<Button>(R.id.btnEditVehicleProfile).setOnClickListener {
            val intent = Intent(this, OnboardingActivity::class.java)
            intent.putExtra(OnboardingActivity.EXTRA_EDIT_MODE, true)
            profileEditLauncher.launch(intent)
        }

        etTesterAlias = findViewById(R.id.etTesterAlias)
        etLogWebhook = findViewById(R.id.etLogWebhook)
        etRemoteConfigUrl = findViewById(R.id.etRemoteConfigUrl)
        etTargetDest = findViewById(R.id.etTargetDest)
        etCurrency = findViewById(R.id.etCurrency)
        etFuelCost = findViewById(R.id.etFuelCost)
        etCommission = findViewById(R.id.etCommission)
        etMinNetKm = findViewById(R.id.etMinNetKm)
        etMaxDetour = findViewById(R.id.etMaxDetour)
        etMinNetHour = findViewById(R.id.etMinNetHour)
        etMaxPickupKm = findViewById(R.id.etMaxPickupKm)
        etMaxTripKm = findViewById(R.id.etMaxTripKm)
        etMaxDurationMin = findViewById(R.id.etMaxDurationMin)
        etMaxExtraTargetMin = findViewById(R.id.etMaxExtraTargetMin)
        etTomTomApiKey = findViewById(R.id.etTomTomApiKey)
        tvProfitCalcPreview = findViewById(R.id.tvProfitCalcPreview)

        findViewById<Button>(R.id.btnClearDest).setOnClickListener {
            etTargetDest.setText("")
            config.targetDestination = ""
            config.targetLat = null
            config.targetLng = null
            config.currentEta = ""
            config.currentEtaMinutes = 0
            refreshStatuses()
            Toast.makeText(this, "Target destination cleared", Toast.LENGTH_SHORT).show()
        }

        btnAlertAll.setOnClickListener {
            config.alertFilterMode = "ALL"
            updateAlertFilterUi()
            refreshStatuses()
        }
        btnAlertGoodOnly.setOnClickListener {
            config.alertFilterMode = "GOOD_ONLY"
            updateAlertFilterUi()
            refreshStatuses()
        }
        btnAlertGreenOnly.setOnClickListener {
            config.alertFilterMode = "GREEN_ONLY"
            updateAlertFilterUi()
            refreshStatuses()
        }

        val liveCalcWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { updateProfitExamplePreview() }
        }
        listOf(etCurrency, etFuelCost, etCommission, etMinNetKm, etMinNetHour).forEach {
            it.addTextChangedListener(liveCalcWatcher)
        }

        tvSubscriptionStatus = findViewById(R.id.tvSubscriptionStatus)
        tvPlanSummary = findViewById(R.id.tvPlanSummary)
        btnPlanMonthly = findViewById(R.id.btnPlanMonthly)
        btnPlanYearly = findViewById(R.id.btnPlanYearly)
        etPromoCode = findViewById(R.id.etPromoCode)
        tvPromoFeedback = findViewById(R.id.tvPromoFeedback)
        btnPayNow = findViewById(R.id.btnPayNow)
        etPaymentUtr = findViewById(R.id.etPaymentUtr)
        tvBetaPromoHint = findViewById(R.id.tvBetaPromoHint)
        tvLastDecision = findViewById(R.id.tvLastDecision)
        tvDebugLogs = findViewById(R.id.tvDebugLogs)

        loadFields()
        selectTab("dashboard")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            locationPermissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
        RemoteConfigManager.getActiveConfig(applicationContext)

        btnPlanMonthly.setOnClickListener {
            selectedPlanYearly = false
            refreshBillingUi()
        }
        btnPlanYearly.setOnClickListener {
            selectedPlanYearly = true
            refreshBillingUi()
        }
        findViewById<Button>(R.id.btnApplyPromo).setOnClickListener {
            val billingCfg = RemoteConfigManager.getActiveConfig(applicationContext).billing
            val result = BillingManager.applyPromoCode(
                applicationContext,
                etPromoCode.text.toString(),
                config,
                billingCfg
            )
            tvPromoFeedback.setTextColor(
                Color.parseColor(if (result.ok) "#059669" else "#DC2626")
            )
            tvPromoFeedback.text = result.message
            Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
            refreshBillingUi()
        }
        btnPayNow.setOnClickListener {
            val billingCfg = RemoteConfigManager.getActiveConfig(applicationContext).billing
            val basePrice = if (selectedPlanYearly) billingCfg.yearlyPriceInr else billingCfg.quarterlyPriceInr
            val finalPrice = BillingManager.discountedPrice(basePrice, config.discountPercent)
            val planLabel = if (selectedPlanYearly) "Yearly Pro" else "3-Month Pro"

            if (finalPrice <= 0) {
                Toast.makeText(this, "Your promo code already gives free access!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            RemoteLogUploader.sendBillingEvent(
                applicationContext,
                "CheckoutOpened",
                mapOf(
                    "provider" to billingCfg.checkoutProvider,
                    "plan" to planLabel,
                    "amount_inr" to finalPrice,
                    "promo_code" to config.appliedPromoCode
                )
            )

            val rawLink = if (selectedPlanYearly) billingCfg.paymentLinkYearly else billingCfg.paymentLinkQuarterly
            val checkoutUrl = BillingManager.buildCheckoutUrl(rawLink, config.appliedPromoCode, config.testerAlias)

            if (checkoutUrl.isNotBlank()) {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(checkoutUrl)))
                }.onFailure {
                    Toast.makeText(this, "Could not open checkout link", Toast.LENGTH_LONG).show()
                }
            } else {
                Toast.makeText(
                    this,
                    "Free during Beta! Enter promo code RAPIDO100 above for 90 days free.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        findViewById<Button>(R.id.btnConfirmUtr).setOnClickListener {
            val billingCfg = RemoteConfigManager.getActiveConfig(applicationContext).billing
            val basePrice = if (selectedPlanYearly) billingCfg.yearlyPriceInr else billingCfg.quarterlyPriceInr
            val finalPrice = BillingManager.discountedPrice(basePrice, config.discountPercent)
            val planLabel = if (selectedPlanYearly) "Yearly Pro" else "3-Month Pro"
            val days = if (selectedPlanYearly) 365 else 90

            val result = BillingManager.activateLicenseKeyDetailed(
                context = applicationContext,
                rawKey = etPaymentUtr.text.toString(),
                planName = planLabel,
                amountInr = finalPrice,
                durationDays = days,
                config = config,
                validLicenseKeys = billingCfg.validLicenseKeys
            )
            tvPromoFeedback.setTextColor(
                Color.parseColor(if (result.ok) "#059669" else "#DC2626")
            )
            tvPromoFeedback.text = result.message
            Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
            if (result.ok) {
                etPaymentUtr.setText("")
                refreshBillingUi()
            }
        }

        switchCopilot.setOnCheckedChangeListener { _, checked ->
            config.copilotEnabled = checked
            refreshStatuses()
        }
        switchSoundChimes.setOnCheckedChangeListener { _, checked -> config.soundChimesEnabled = checked }
        findViewById<Button>(R.id.btnTestGreenSound).setOnClickListener { OfferSoundPlayer.playGreen(this) }
        findViewById<Button>(R.id.btnTestOrangeSound).setOnClickListener { OfferSoundPlayer.playOrange(this) }
        findViewById<Button>(R.id.btnTestRedSound).setOnClickListener { OfferSoundPlayer.playRed(this) }
        switchDebug.setOnCheckedChangeListener { _, checked -> config.debugModeEnabled = checked }

        findViewById<Button>(R.id.btnNotifSettings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<Button>(R.id.btnA11ySettings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.btnOverlaySettings).setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
        findViewById<Button>(R.id.btnLocationPerm).setOnClickListener {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            saveFields()
            refreshStatuses()
            Toast.makeText(this, "Settings saved ✓", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnSyncRemoteConfig).setOnClickListener {
            saveFields()
            RemoteConfigManager.forceRefresh(applicationContext) { ok, msg ->
                runOnUiThread {
                    tvRemoteConfigVersion.text = "v${config.activeConfigVersion}"
                    Toast.makeText(this, if (ok) msg else "Sync failed: $msg", Toast.LENGTH_LONG).show()
                    refreshBillingUi()
                }
            }
        }

        findViewById<Button>(R.id.btnTestWebhook).setOnClickListener {
            saveFields()
            RemoteLogUploader.sendTestLog(applicationContext) { ok, msg ->
                runOnUiThread {
                    Toast.makeText(
                        this,
                        if (ok) "Test log sent ($msg)" else "Log send failed: $msg",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        findViewById<Button>(R.id.btnSimulateAccept).setOnClickListener {
            saveFields()
            simulateOffer(
                ParsedRideOffer(
                    platform = "Rapido",
                    fareAmount = 260.0,
                    currencySymbol = config.currencySymbol,
                    pickupKm = 0.4,
                    tripKm = 8.2,
                    pickupLocation = "Indiranagar",
                    dropLocation = config.targetDestination.ifBlank { "Koramangala" },
                    durationMin = 22
                ),
                scenario = "GREEN"
            )
        }

        findViewById<Button>(R.id.btnSimulateDecline).setOnClickListener {
            saveFields()
            simulateOffer(
                ParsedRideOffer(
                    platform = "Uber",
                    fareAmount = 115.0,
                    currencySymbol = config.currencySymbol,
                    pickupKm = 2.4,
                    tripKm = 7.6,
                    pickupLocation = "MG Road",
                    dropLocation = "Yelahanka",
                    durationMin = 38
                ),
                scenario = "RED"
            )
        }

        findViewById<Button>(R.id.btnCopyDebug).setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("RideCopilotDebug", config.debugLogs))
            Toast.makeText(this, "Logs copied", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnClearDebug).setOnClickListener {
            config.clearDebugLogs()
            tvDebugLogs.text = config.debugLogs
        }
    }

    override fun onResume() {
        super.onResume()
        if (reloadFieldsOnResume) {
            loadFields()
            reloadFieldsOnResume = false
        }
        refreshStatuses()
        liveRefreshHandler.removeCallbacks(liveRefreshRunnable)
        liveRefreshHandler.postDelayed(liveRefreshRunnable, 2_000L)
    }

    override fun onPause() {
        super.onPause()
        liveRefreshHandler.removeCallbacks(liveRefreshRunnable)
    }

    private fun loadFields() {
        switchCopilot.isChecked = config.copilotEnabled
        switchSoundChimes.isChecked = config.soundChimesEnabled
        switchDebug.isChecked = config.debugModeEnabled
        etTesterAlias.setText(config.testerAlias)
        etLogWebhook.setText(config.logWebhookUrl)
        etRemoteConfigUrl.setText(config.remoteConfigUrl)
        etTargetDest.setText(config.targetDestination)
        etCurrency.setText(config.currencySymbol)
        etFuelCost.setText(config.fuelCostPerKm.toString())
        etCommission.setText(config.commissionPercent.toString())
        etMinNetKm.setText(config.minNetPerKm.toString())
        etMaxDetour.setText(config.maxDetourKm.toString())
        etMinNetHour.setText(config.minNetPerHour.toString())
        etMaxPickupKm.setText(config.maxPickupKm.toString())
        etMaxTripKm.setText(config.maxTripKm.toString())
        etMaxDurationMin.setText(config.maxDurationMin.toString())
        etMaxExtraTargetMin.setText(config.maxExtraTargetMin.toString())
        etTomTomApiKey.setText(config.tomtomApiKey)
        updateAlertFilterUi()
        updateProfitExamplePreview()
        tvLastDecision.text = config.lastDecisionSummary
        tvDebugLogs.text = config.debugLogs
        tvRemoteConfigVersion.text = "v${config.activeConfigVersion}"
        val namePart = config.driverFirstName.ifBlank { "Driver" }
        val modelPart = config.vehicleModelName.ifBlank { VehicleCategory.fromName(config.vehicleCategory).label }
        val fuelPart = FuelType.fromName(config.vehicleFuelType).label
        tvDriverProfileBanner.text = "Hi $namePart · $modelPart ($fuelPart)"
        tvSettingsProfileSummary.text = "$namePart (${config.driverPhone.ifBlank { "No phone" }}) · $modelPart ($fuelPart)"
    }

    private fun saveFields() {
        config.testerAlias = etTesterAlias.text.toString()
        config.logWebhookUrl = etLogWebhook.text.toString()
        config.remoteConfigUrl = etRemoteConfigUrl.text.toString()
        val dest = etTargetDest.text.toString().trim()
        config.targetDestination = dest
        config.currencySymbol = etCurrency.text.toString().trim().ifEmpty { "₹" }
        config.fuelCostPerKm = etFuelCost.text.toString().toDoubleOrNull() ?: 3.5
        config.commissionPercent = etCommission.text.toString().toDoubleOrNull() ?: 20.0
        config.minNetPerKm = etMinNetKm.text.toString().toDoubleOrNull() ?: 14.0
        config.maxDetourKm = etMaxDetour.text.toString().toDoubleOrNull() ?: 1.0
        config.minNetPerHour = etMinNetHour.text.toString().toDoubleOrNull() ?: 180.0
        config.maxPickupKm = etMaxPickupKm.text.toString().toDoubleOrNull() ?: 3.5
        config.maxTripKm = etMaxTripKm.text.toString().toDoubleOrNull() ?: 25.0
        config.maxDurationMin = etMaxDurationMin.text.toString().toIntOrNull() ?: 45
        config.maxExtraTargetMin = etMaxExtraTargetMin.text.toString().toIntOrNull() ?: 5
        config.tomtomApiKey = etTomTomApiKey.text.toString()

        if (dest.isNotBlank()) {
            config.targetLat = null
            config.targetLng = null
            executor.execute {
                val point = GeoHelper.geocodeAddress(applicationContext, dest)
                if (point != null && config.targetDestination == dest) {
                    config.targetLat = point.lat
                    config.targetLng = point.lng
                }
            }
        }
    }

    private fun updateProfitExamplePreview() {
        val cur = etCurrency.text.toString().trim().ifEmpty { "₹" }
        val fuel = etFuelCost.text.toString().toDoubleOrNull() ?: config.fuelCostPerKm
        val comm = etCommission.text.toString().toDoubleOrNull() ?: config.commissionPercent
        val minKm = etMinNetKm.text.toString().toDoubleOrNull() ?: config.minNetPerKm
        val sampleGross = 150.0
        val sampleKm = 7.0
        val net = sampleGross * (1.0 - comm / 100.0) - sampleKm * fuel
        val netPerKm = net / sampleKm
        val netPerKmR = (netPerKm * 10.0).roundToInt() / 10.0
        val badge = when {
            netPerKm >= minKm -> "🟢 ACCEPT"
            netPerKm >= minKm * 0.72 -> "🟠 MAYBE"
            else -> "🔴 SKIP"
        }
        tvProfitCalcPreview.text = "Live check: $cur${sampleGross.toInt()} · 7 km → Net $cur${net.roundToInt()} ($cur$netPerKmR/km) → $badge"
    }

    private fun setFeedFilter(filter: String) {
        activeFeedFilter = filter
        val pills = listOf(
            btnFilterAll to "ALL",
            btnFilterAccept to "ACCEPT",
            btnFilterMaybe to "MAYBE",
            btnFilterDecline to "DECLINE",
            btnFilterLogged to "LOGGED"
        )
        for ((btn, key) in pills) {
            if (key == filter) {
                btn.setBackgroundResource(R.drawable.bg_chip_selected)
                btn.setTextColor(Color.WHITE)
            } else {
                btn.setBackgroundResource(R.drawable.bg_chip_unselected)
                btn.setTextColor(Color.parseColor("#374151"))
            }
        }
        refreshDashboardUi(force = true)
    }

    private fun simulateOffer(offer: ParsedRideOffer, scenario: String) {
        val current = LatLngPoint(12.9716, 77.5946)
        val target = LatLngPoint(12.9352, 77.6245)
        val pickup = when (scenario) {
            "GREEN" -> LatLngPoint(12.9380, 77.6225) // ~0.4 km from Maps dest
            "ORANGE" -> LatLngPoint(12.9465, 77.6195) // ~1.4 km slight detour
            else -> LatLngPoint(12.9800, 77.5800) // far from Maps dest
        }

        val settings = CopilotSettings(
            currencySymbol = config.currencySymbol,
            fuelCostPerKm = config.fuelCostPerKm,
            commissionPercent = config.commissionPercent,
            minNetPerKm = config.minNetPerKm,
            maxDetourKm = config.maxDetourKm,
            targetDestination = config.targetDestination.ifBlank { "Koramangala" },
            targetPoint = target,
            minNetPerHour = config.minNetPerHour,
            maxPickupKm = config.maxPickupKm,
            maxTripKm = config.maxTripKm,
            maxDurationMin = config.maxDurationMin
        )

        val eval = RouteAndProfitCalculator.evaluate(offer, settings, current, pickup)
        config.lastDecisionSummary = "${eval.headline}\n${eval.subtitle}"
        tvLastDecision.text = config.lastDecisionSummary

        val overlayOk = Settings.canDrawOverlays(this)
        val saved = historyStore.recordOffer(
            eval = eval,
            dropLocation = offer.dropLocation ?: settings.targetDestination,
            currencySymbol = settings.currencySymbol,
            accepted = false,
            pickupLocation = offer.pickupLocation ?: "",
            mapsDestination = settings.targetDestination,
            bannerShown = overlayOk,
            filterNote = "Simulated test · ${eval.filterReason ?: "matches all rules"}"
        )

        if (config.soundChimesEnabled) {
            OfferSoundPlayer.playForVerdict(this, eval.verdict)
        }
        refreshDashboardUi(force = true)

        if (overlayOk) {
            OfferOverlayService.show(
                context = this,
                eval = eval,
                speak = false,
                entryId = saved.id,
                currencySymbol = settings.currencySymbol
            )
        } else {
            BannerPreviewDialog.show(
                activity = this,
                eval = eval,
                currencySymbol = settings.currencySymbol,
                noteText = "Saved to Live Offer Feed · Enable Overlay permission in Settings to float this live over Google Maps.",
                onLogClick = {
                    historyStore.markAcceptedById(saved.id)
                    refreshDashboardUi(force = true)
                    Toast.makeText(this, "Logged to today's earnings ✓", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    private fun setPermBadge(pill: TextView, ok: Boolean, optional: Boolean = false) {
        when {
            ok -> {
                pill.text = "✓ ON"
                pill.setBackgroundResource(R.drawable.bg_badge_green)
                pill.setTextColor(Color.parseColor("#166534"))
            }
            optional -> {
                pill.text = "OPT"
                pill.setBackgroundResource(R.drawable.bg_badge_amber)
                pill.setTextColor(Color.parseColor("#92400E"))
            }
            else -> {
                pill.text = "OFF"
                pill.setBackgroundResource(R.drawable.bg_badge_red)
                pill.setTextColor(Color.parseColor("#B91C1C"))
            }
        }
    }

    private fun refreshStatuses() {
        val lang = config.appLanguage
        val notifOk = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        tvNotifStatus.text = if (notifOk) "Notifications (Maps + offers)" else "Notifications (Maps + offers)"
        setPermBadge(tvNotifPill, notifOk)

        val a11yOk = isAccessibilityEnabled()
        tvA11yStatus.text = "Offer reader (read-only)"
        setPermBadge(tvA11yPill, a11yOk)

        val overlayOk = Settings.canDrawOverlays(this)
        tvOverlayStatus.text = "Floating banner (Overlay)"
        setPermBadge(tvOverlayPill, overlayOk)

        val locOk = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        tvLocationStatus.text = "Location (GPS accuracy)"
        setPermBadge(tvLocationPill, locOk, optional = true)

        if (config.copilotEnabled) {
            btnHeroToggle.text = AppStrings.heroStatusOn(lang)
            btnHeroToggle.setBackgroundResource(R.drawable.bg_badge_green)
            btnHeroToggle.setTextColor(Color.parseColor("#166534"))
        } else {
            btnHeroToggle.text = AppStrings.heroStatusOff(lang)
            btnHeroToggle.setBackgroundResource(R.drawable.bg_badge_amber)
            btnHeroToggle.setTextColor(Color.parseColor("#92400E"))
        }

        val grantedCount = listOf(notifOk, a11yOk, overlayOk).count { it }
        val activeCfgNow = RemoteConfigManager.getActiveConfig(applicationContext)
        val ann = activeCfgNow.announcement
        AnnouncementNotifier.sync(applicationContext, ann)
        val annSig = "${ann.id}|${ann.title}|${ann.body}|${ann.ctaUrl}"
        val shouldShowAnn = ann.enabled && ann.body.isNotBlank() &&
            (!ann.dismissible || annSig != config.dismissedAnnouncementId)
        if (shouldShowAnn) {
            cardAnnouncement.visibility = View.VISIBLE
            tvAnnouncementTitle.text = ann.title.ifBlank { "📢 Tafer Update" }
            tvAnnouncementBody.text = ann.body
            btnDismissAnnouncement.visibility = if (ann.dismissible) View.VISIBLE else View.GONE
            btnDismissAnnouncement.setOnClickListener {
                config.dismissedAnnouncementId = annSig
                cardAnnouncement.visibility = View.GONE
            }
            if (ann.ctaLabel.isNotBlank() && ann.ctaUrl.isNotBlank()) {
                btnAnnouncementCta.visibility = View.VISIBLE
                btnAnnouncementCta.text = ann.ctaLabel
                btnAnnouncementCta.setOnClickListener {
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ann.ctaUrl)))
                    }
                }
            } else {
                btnAnnouncementCta.visibility = View.GONE
            }
        } else {
            cardAnnouncement.visibility = View.GONE
        }

        val billingCfgNow = activeCfgNow.billing
        val accessNow = BillingManager.getAccessStatus(config, billingCfgNow)
        btnTabDashboard.text = AppStrings.tabDashboard(lang)
        btnTabSettings.text = AppStrings.tabSettings(lang)
        btnTabBilling.text = AppStrings.tabPro(lang)
        findViewById<TextView>(R.id.tvDashboardTitle).text = AppStrings.dashboardSectionTitle(lang)
        findViewById<TextView>(R.id.tvKpiLabelNet).text = AppStrings.kpiNetProfit(lang)
        findViewById<TextView>(R.id.tvKpiLabelAvg).text = AppStrings.kpiAvgNetKm(lang)
        findViewById<TextView>(R.id.tvKpiLabelAccepted).text = AppStrings.kpiAcceptedRides(lang)
        findViewById<TextView>(R.id.tvKpiLabelFiltered).text = AppStrings.kpiOffersFiltered(lang)
        findViewById<TextView>(R.id.tvFeedTitle).text = AppStrings.feedTitle(lang)
        findViewById<TextView>(R.id.tvQuickTestLabel).text = AppStrings.quickTestLabel(lang)
        findViewById<TextView>(R.id.tvSettingsQuickTitle).text = AppStrings.settingsQuickTitle(lang)
        findViewById<TextView>(R.id.tvSettingsProfileTitle).text = AppStrings.settingsProfileTitle(lang)
        findViewById<TextView>(R.id.tvSettingsProfitTitle).text = AppStrings.settingsProfitTitle(lang)
        findViewById<TextView>(R.id.tvSettingsRouteTitle).text = AppStrings.settingsRouteTitle(lang)
        findViewById<TextView>(R.id.tvSettingsPermissionsTitle).text = AppStrings.settingsPermissionsTitle(lang)
        findViewById<Button>(R.id.btnSave).text = AppStrings.btnSaveSettings(lang)
        findViewById<Button>(R.id.btnEditVehicleProfile).text = AppStrings.btnEditProfile(lang)
        findViewById<Button>(R.id.btnClearHistory).text = AppStrings.btnClear(lang)
        btnFixSetup.text = AppStrings.btnCompleteSetup(lang)

        val spLang = findViewById<Spinner>(R.id.spinnerAppLanguage)
        val wantIdx = AppStrings.indexOfLang(lang)
        if (spLang.selectedItemPosition != wantIdx) {
            spLang.setSelection(wantIdx, false)
        }

        if (accessNow.state == SubscriptionState.EXPIRED) {
            cardLiveStatus.setBackgroundResource(R.drawable.bg_card_red_soft)
            tvLiveStatusTitle.setTextColor(Color.parseColor("#991B1B"))
            tvLiveStatusTitle.text = AppStrings.accessPaused(lang)
            tvLiveMapsDest.setTextColor(Color.parseColor("#B91C1C"))
            tvLiveMapsDest.text = accessNow.label
            tvLiveFilterRule.visibility = View.GONE
            btnFixSetup.visibility = View.GONE
        } else if (!config.copilotEnabled) {
            cardLiveStatus.setBackgroundResource(R.drawable.bg_card_white)
            tvLiveStatusTitle.setTextColor(Color.parseColor("#455A64"))
            tvLiveStatusTitle.text = AppStrings.copilotPaused(lang)
            tvLiveMapsDest.setTextColor(Color.parseColor("#607D8B"))
            tvLiveMapsDest.text = AppStrings.copilotPausedDesc(lang)
            tvLiveFilterRule.visibility = View.GONE
            btnFixSetup.visibility = View.GONE
        } else if (grantedCount < 3) {
            cardLiveStatus.setBackgroundResource(R.drawable.bg_card_amber_soft)
            tvLiveStatusTitle.setTextColor(Color.parseColor("#92400E"))
            tvLiveStatusTitle.text = AppStrings.setupIncomplete(lang, grantedCount)
            tvLiveMapsDest.setTextColor(Color.parseColor("#B45309"))
            tvLiveMapsDest.text = AppStrings.setupIncompleteDesc(lang)
            tvLiveFilterRule.visibility = View.GONE
            btnFixSetup.visibility = View.VISIBLE
        } else {
            cardLiveStatus.setBackgroundResource(R.drawable.bg_card_green_soft)
            tvLiveStatusTitle.setTextColor(Color.parseColor("#065F46"))
            tvLiveStatusTitle.text = AppStrings.copilotActive(lang)
            tvLiveMapsDest.setTextColor(Color.parseColor("#065F46"))
            val hasDest = config.targetDestination.isNotBlank()
            val hasGps = config.targetLat != null && config.targetLng != null
            val etaPart = config.currentEta.takeIf { it.isNotBlank() }?.let { " (ETA $it)" } ?: ""
            val agePart = if (config.lastMapsUpdatedMs > 0L) {
                val sec = ((System.currentTimeMillis() - config.lastMapsUpdatedMs) / 1000L).coerceAtLeast(0L)
                if (sec < 60L) " · ${sec}s" else " · ${sec / 60L}m"
            } else ""
            tvLiveMapsDest.text = if (hasDest) {
                val gpsTag = if (hasGps) AppStrings.gpsLocked(lang) else "Geocoding..."
                "📍 Google Maps: ${config.targetDestination}$etaPart · $gpsTag$agePart"
            } else {
                AppStrings.mapsWaiting(lang)
            }
            val filterLabel = when (config.alertFilterMode) {
                "GREEN_ONLY" -> "Green only"
                "GOOD_ONLY" -> "Green + Orange"
                else -> "All offers"
            }
            tvLiveFilterRule.visibility = View.VISIBLE
            tvLiveFilterRule.setTextColor(Color.parseColor("#047857"))
            tvLiveFilterRule.text = AppStrings.filterPrefix(lang, filterLabel, config.maxDetourKm, config.maxExtraTargetMin)
            btnFixSetup.visibility = View.GONE
        }

        tvRemoteConfigVersion.text = "v${config.activeConfigVersion}"
        tvLastDecision.text = config.lastDecisionSummary
        tvDebugLogs.text = config.debugLogs
        refreshBillingUi()
        refreshDashboardUi(force = false)
    }

    private fun selectTab(tab: String) {
        sectionDashboard.visibility = if (tab == "dashboard") View.VISIBLE else View.GONE
        sectionSettings.visibility = if (tab == "settings") View.VISIBLE else View.GONE
        sectionBilling.visibility = if (tab == "billing") View.VISIBLE else View.GONE

        val tabs = listOf(
            btnTabDashboard to (tab == "dashboard"),
            btnTabSettings to (tab == "settings"),
            btnTabBilling to (tab == "billing")
        )
        for ((btn, active) in tabs) {
            if (active) {
                btn.setBackgroundResource(R.drawable.bg_pill_active)
                btn.setTextColor(Color.parseColor("#5956E9"))
            } else {
                btn.setBackgroundColor(Color.TRANSPARENT)
                btn.setTextColor(Color.parseColor("#6B7280"))
            }
        }
    }

    private fun refreshDashboardUi(force: Boolean = false) {
        val entries = historyStore.getAll()
        val lang = config.appLanguage
        val cur = config.currencySymbol
        val sig = "$lang|$cur|$activeFeedFilter|${entries.size}|${entries.joinToString(",") { "${it.id}:${it.accepted}:${it.verdict}:${it.filterNote.hashCode()}" }}"
        if (!force && sig == lastDashboardSignature) return
        lastDashboardSignature = sig

        val stats = RideHistoryStore.computeStats(entries, RideHistoryStore.startOfTodayMs())
        tvKpiNetToday.text = "$cur${stats.totalNet.roundToInt()}"
        val avgRounded = (stats.avgNetPerKm * 10.0).roundToInt() / 10.0
        tvKpiAvgNetKm.text = "$cur$avgRounded/km"
        val kmRounded = (stats.totalKm * 10.0).roundToInt() / 10.0
        tvKpiAcceptedRides.text = "${stats.acceptedCount} rides · $kmRounded km"
        tvKpiOffersSeen.text = "${stats.seenCount} checked · ${stats.shownCount} shown · ${stats.filteredOutCount} filtered"

        val costs = (stats.totalGross - stats.totalNet).coerceAtLeast(0.0)
        val allStats = RideHistoryStore.computeStats(entries, 0L)
        tvRevenueBreakdown.text = "Gross today: $cur${stats.totalGross.roundToInt()}  ·  Comm & fuel: -$cur${costs.roundToInt()}  ·  All-time net: $cur${allStats.totalNet.roundToInt()}"

        tvPlatformBreakdown.text = if (stats.byPlatform.isEmpty()) {
            "No accepted rides logged today yet. Tap 'Log ✓' on an offer to track earnings."
        } else {
            stats.byPlatform.entries.joinToString("  |  ") { (plat, pair) ->
                "$plat: ${pair.first} ($cur${pair.second.roundToInt()})"
            }
        }

        val filteredEntries = when (activeFeedFilter) {
            "ACCEPT" -> entries.filter { it.verdict == "ACCEPT" }
            "MAYBE" -> entries.filter { it.verdict == "MAYBE" }
            "DECLINE" -> entries.filter { it.verdict == "DECLINE" }
            "LOGGED" -> entries.filter { it.accepted }
            else -> entries
        }

        llRideHistoryList.removeAllViews()
        val density = resources.displayMetrics.density
        val pad = (13 * density).toInt()
        val marginBottom = (9 * density).toInt()

        if (filteredEntries.isEmpty()) {
            val emptyCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundResource(R.drawable.bg_card_white)
                elevation = 2 * density
                setPadding((18 * density).toInt(), (22 * density).toInt(), (18 * density).toInt(), (22 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            val iconCircle = TextView(this).apply {
                text = if (entries.isEmpty()) "🚗" else "🔍"
                textSize = 26f
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_circle_indigo)
                val sz = (56 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(sz, sz)
            }
            val emptyTitle = TextView(this).apply {
                text = if (entries.isEmpty()) AppStrings.emptyTitle(lang) else "No offers match this filter"
                textSize = 15f
                setTextColor(Color.parseColor("#18181B"))
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, (10 * density).toInt(), 0, (4 * density).toInt())
            }
            val emptySub = TextView(this).apply {
                text = if (entries.isEmpty()) AppStrings.emptySubtitle(lang) else "Switch back to 'All' to see every tracked offer."
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#6B7280"))
            }
            emptyCard.addView(iconCircle)
            emptyCard.addView(emptyTitle)
            emptyCard.addView(emptySub)
            llRideHistoryList.addView(emptyCard)
            return
        }

        for (entry in filteredEntries.take(25)) {
            val bgRes = when (entry.verdict) {
                "ACCEPT" -> R.drawable.bg_offer_accent_green
                "MAYBE" -> R.drawable.bg_offer_accent_amber
                else -> R.drawable.bg_offer_accent_red
            }
            val accentColor = when (entry.verdict) {
                "ACCEPT" -> Color.parseColor("#065F46")
                "MAYBE" -> Color.parseColor("#92400E")
                else -> Color.parseColor("#9F1239")
            }
            val badgeBgRes = when (entry.verdict) {
                "ACCEPT" -> R.drawable.bg_badge_green
                "MAYBE" -> R.drawable.bg_badge_amber
                else -> R.drawable.bg_badge_red
            }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((16 * density).toInt(), pad, pad, pad)
                setBackgroundResource(bgRes)
                elevation = 1.5f * density
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = marginBottom }
            }

            // HEADER ROW: VERDICT PILL + PLATFORM/TIME + LOG BUTTON
            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val verdictBadge = AppStrings.verdictBadge(lang, entry.verdict)
            val timeStr = RideHistoryStore.formatTime(entry.timestampMs)

            val metaCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val pillRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val verdictPill = TextView(this).apply {
                text = verdictBadge
                textSize = 10.5f
                setTextColor(accentColor)
                setTypeface(null, android.graphics.Typeface.BOLD)
                setBackgroundResource(badgeBgRes)
                setPadding((8 * density).toInt(), (3 * density).toInt(), (8 * density).toInt(), (3 * density).toInt())
            }
            val platformTimeTv = TextView(this).apply {
                text = "  ${entry.platform} · $timeStr"
                textSize = 12f
                setTextColor(Color.parseColor("#0F172A"))
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            pillRow.addView(verdictPill)
            pillRow.addView(platformTimeTv)

            val netKmR = (entry.netPerKm * 10.0).roundToInt() / 10.0
            val kmR = (entry.totalKm * 10.0).roundToInt() / 10.0
            val moneyTv = TextView(this).apply {
                text = "Net ${entry.currencySymbol}${entry.netProfit.roundToInt()}  ·  ${entry.currencySymbol}$netKmR/km  ·  $kmR km"
                textSize = 13.5f
                fontFeatureSettings = "tnum"
                setTextColor(accentColor)
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, (5 * density).toInt(), 0, 0)
            }
            metaCol.addView(pillRow)
            metaCol.addView(moneyTv)

            val btnLogToggle = Button(this).apply {
                text = AppStrings.loggedBtnLabel(lang, entry.accepted)
                isAllCaps = false
                textSize = 11.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding((12 * density).toInt(), (6 * density).toInt(), (12 * density).toInt(), (6 * density).toInt())
                minWidth = 0
                minimumWidth = 0
                minHeight = (36 * density).toInt()
                minimumHeight = (36 * density).toInt()
                if (entry.accepted) {
                    setBackgroundResource(R.drawable.bg_chip_selected)
                    setTextColor(Color.WHITE)
                } else {
                    setBackgroundResource(R.drawable.bg_chip_unselected)
                    setTextColor(Color.parseColor("#0F172A"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = (8 * density).toInt() }
                setOnClickListener {
                    historyStore.toggleAccepted(entry.id)
                    refreshDashboardUi(force = true)
                }
            }
            headerRow.addView(metaCol)
            headerRow.addView(btnLogToggle)

            val routeSummary = if (entry.pickupLocation.isNotBlank() || entry.dropLocation.isNotBlank()) {
                "${entry.pickupLocation.ifBlank { "Pickup" }} → ${entry.dropLocation.ifBlank { "Drop" }}"
            } else {
                ""
            }
            val mapsLine = if (entry.mapsDestination.isNotBlank()) {
                val distPart = entry.destToPickupKm?.let {
                    val dR = (it * 10.0).roundToInt() / 10.0
                    " ($dR km away)"
                } ?: ""
                "Maps: ${entry.mapsDestination}$distPart"
            } else {
                ""
            }
            val alertBadge = AppStrings.alertBadge(lang, entry.bannerShown)
            val footerParts = buildList {
                add("Gross ${entry.currencySymbol}${entry.grossFare.roundToInt()}")
                if (routeSummary.isNotBlank()) add(routeSummary)
                if (mapsLine.isNotBlank()) add(mapsLine)
                add(alertBadge)
                entry.filterNote.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            val detailTv = TextView(this).apply {
                text = footerParts.joinToString("\n")
                textSize = 11.5f
                setLineSpacing(2f * density, 1f)
                setTextColor(Color.parseColor("#475569"))
                setPadding(0, (6 * density).toInt(), 0, 0)
            }

            card.addView(headerRow)
            card.addView(detailTv)
            llRideHistoryList.addView(card)
        }
    }

    private fun refreshBillingUi() {
        val billingCfg = RemoteConfigManager.getActiveConfig(applicationContext).billing
        val status = BillingManager.getAccessStatus(config, billingCfg)
        tvSubscriptionStatus.text = status.label

        val qFinal = BillingManager.discountedPrice(billingCfg.quarterlyPriceInr, config.discountPercent)
        val yFinal = BillingManager.discountedPrice(billingCfg.yearlyPriceInr, config.discountPercent)
        val qPerMo = (qFinal / 3.0).roundToInt()
        val yPerMo = (yFinal / 12.0).roundToInt()
        btnPlanMonthly.text = if (selectedPlanYearly) "3 Months ₹$qFinal\n(~₹$qPerMo/mo)" else "✓ 3 Months ₹$qFinal\n(~₹$qPerMo/mo)"
        btnPlanYearly.text = if (selectedPlanYearly) "✓ Yearly ₹$yFinal\n(~₹$yPerMo/mo)" else "Yearly ₹$yFinal\n(~₹$yPerMo/mo)"

        val basePrice = if (selectedPlanYearly) billingCfg.yearlyPriceInr else billingCfg.quarterlyPriceInr
        val finalPrice = if (selectedPlanYearly) yFinal else qFinal
        val period = if (selectedPlanYearly) "year" else "3 months"
        tvPlanSummary.text = if (config.discountPercent in 1..99 && config.appliedPromoCode.isNotBlank()) {
            "Selected: ₹$finalPrice/$period (was ₹$basePrice · ${config.discountPercent}% off with ${config.appliedPromoCode})"
        } else {
            "Selected: ₹$finalPrice/$period · Pay with UPI or Card via ${billingCfg.checkoutProvider}"
        }
        btnPayNow.text = if (finalPrice <= 0) "Free Pro Active ✓" else "Pay ₹$finalPrice (UPI / Card)"

        val hasCheckout = billingCfg.paymentLinkQuarterly.isNotBlank() || billingCfg.paymentLinkYearly.isNotBlank()
        tvBetaPromoHint.visibility = if (hasCheckout) View.GONE else View.VISIBLE
    }

    private fun updateAlertFilterUi() {
        val mode = config.alertFilterMode
        val items = listOf(
            btnAlertAll to "ALL",
            btnAlertGoodOnly to "GOOD_ONLY",
            btnAlertGreenOnly to "GREEN_ONLY"
        )
        for ((btn, key) in items) {
            if (key == mode) {
                btn.setBackgroundResource(R.drawable.bg_pill_active)
                btn.setTextColor(Color.parseColor("#5956E9"))
            } else {
                btn.setBackgroundColor(Color.TRANSPARENT)
                btn.setTextColor(Color.parseColor("#6B7280"))
            }
        }
        tvAlertFilterDesc.text = when (mode) {
            "GREEN_ONLY" -> "Quiet mode: only banner & chime for 🟢 ACCEPT rides."
            "GOOD_ONLY" -> "Hides bad rides: banner & chime for 🟢 ACCEPT and 🟠 MAYBE."
            else -> "Shows banner & plays chime for every ride offer (🟢 / 🟠 / 🔴)."
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val am = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)
        return enabled.any { it.resolveInfo.serviceInfo.packageName == packageName }
    }
}
