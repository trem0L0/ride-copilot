package com.ridecopilot

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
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
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var config: ConfigStore
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var historyStore: RideHistoryStore
    private lateinit var feedbackStore: FeedbackStore
    private lateinit var powerFeaturesUi: CopilotPowerFeaturesUi

    private lateinit var switchHeroToggle: SwitchMaterial
    private lateinit var btnTabDashboard: Button
    private lateinit var btnTabSettings: Button
    private lateinit var btnTabFeedback: Button
    private lateinit var btnTabBilling: Button
    private lateinit var sectionDashboard: LinearLayout
    private lateinit var sectionSettings: LinearLayout
    private lateinit var sectionFeedback: LinearLayout
    private lateinit var sectionBilling: LinearLayout

    private lateinit var tvFeedbackTitle: TextView
    private lateinit var tvFeedbackSubtitle: TextView
    private lateinit var btnFeedbackWhatsApp: Button
    private lateinit var btnFeedbackEmail: Button
    private lateinit var llFeedbackThread: LinearLayout
    private lateinit var tvFeedbackCategoryLabel: TextView
    private lateinit var btnFbCatBug: Button
    private lateinit var btnFbCatQuestion: Button
    private lateinit var btnFbCatParse: Button
    private lateinit var btnFbCatIdea: Button
    private lateinit var etFeedbackInput: EditText
    private lateinit var switchFeedbackAttachLogs: SwitchMaterial
    private lateinit var btnSendFeedback: Button
    private var selectedFeedbackCategory: String = "BUG"
    private var lastFeedbackSignature: String = ""
    private var activeTabName: String = "dashboard"
    private var mainScrollView: ScrollView? = null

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
    private var feedExpandedLimit = 10
    private var lastDashboardSignature = ""
    private var lastAppliedLang = ""
    private var lastDebugLogsText = ""
    private var reloadFieldsOnResume = false
    private var isBindingFields = false

    private lateinit var switchCopilot: SwitchMaterial
    private lateinit var switchSoundChimes: SwitchMaterial
    private lateinit var switchVoiceAlerts: SwitchMaterial
    private lateinit var btnAlertAll: Button
    private lateinit var btnAlertGoodOnly: Button
    private lateinit var btnAlertGreenOnly: Button
    private lateinit var tvAlertFilterDesc: TextView
    private lateinit var btnPosAuto: Button
    private lateinit var btnPosTop: Button
    private lateinit var btnPosBottom: Button
    private lateinit var btnModeAuto: Button
    private lateinit var btnModeDelivery: Button
    private lateinit var btnModeRide: Button
    private lateinit var etOverlayDurationSec: EditText
    private lateinit var etDeliveryMinNetKm: EditText
    private lateinit var etDeliveryMinNetHour: EditText
    private lateinit var etDeliveryAvgWaitMin: EditText
    private lateinit var etDeliveryMaxTripKm: EditText

    private lateinit var tvNotifStatus: TextView
    private lateinit var tvNotifPill: TextView
    private lateinit var tvA11yStatus: TextView
    private lateinit var tvA11yPill: TextView
    private lateinit var tvOverlayStatus: TextView
    private lateinit var tvOverlayPill: TextView
    private lateinit var tvLocationStatus: TextView
    private lateinit var tvLocationPill: TextView
    private lateinit var tvBatteryStatus: TextView
    private lateinit var tvBatteryPill: TextView

    private lateinit var tvRemoteConfigVersion: TextView
    private lateinit var tvTelemetryHealth: TextView
    private lateinit var tvDriverProfileBanner: TextView
    private lateinit var tvSettingsProfileSummary: TextView
    private lateinit var cardAppUpdate: LinearLayout
    private lateinit var tvAppUpdateTitle: TextView
    private lateinit var tvAppUpdateBody: TextView
    private lateinit var btnInstallAppUpdate: Button
    private lateinit var cardAnnouncement: LinearLayout
    private lateinit var tvAnnouncementTitle: TextView
    private lateinit var tvAnnouncementBody: TextView
    private lateinit var btnAnnouncementCta: Button
    private lateinit var btnDismissAnnouncement: View
    private lateinit var btnClearDest: View
    private lateinit var cardLiveStatus: LinearLayout
    private lateinit var tvLiveStatusTitle: TextView
    private lateinit var tvLiveMapsDest: TextView
    private lateinit var tvLiveFilterRule: TextView
    private lateinit var btnFixSetup: Button

    private val liveRefreshHandler = Handler(Looper.getMainLooper())
    private val liveRefreshRunnable = object : Runnable {
        override fun run() {
            refreshStatuses()
            liveRefreshHandler.postDelayed(this, 5_000L)
        }
    }

    private val remoteConfigListener: (ParserConfig) -> Unit = { _ ->
        if (!isFinishing && !isDestroyed) {
            runOnUiThread {
                if (!etLogWebhook.hasFocus()) {
                    etLogWebhook.setText(config.resolveEffectiveWebhookUrl(RemoteConfigManager.getActiveConfig(applicationContext)))
                }
                refreshStatuses()
            }
        }
    }

    private lateinit var etTesterAlias: EditText
    private lateinit var etLogWebhook: EditText
    private lateinit var etRemoteConfigUrl: EditText
    private lateinit var etTargetDest: EditText
    private lateinit var etCurrency: EditText
    private lateinit var tvFuelPriceLabel: TextView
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
        feedbackStore = FeedbackStore(applicationContext)
        switchHeroToggle = findViewById(R.id.switchHeroToggle)
        btnTabDashboard = findViewById(R.id.btnTabDashboard)
        btnTabSettings = findViewById(R.id.btnTabSettings)
        btnTabFeedback = findViewById(R.id.btnTabFeedback)
        btnTabBilling = findViewById(R.id.btnTabBilling)
        sectionDashboard = findViewById(R.id.sectionDashboard)
        sectionSettings = findViewById(R.id.sectionSettings)
        sectionFeedback = findViewById(R.id.sectionFeedback)
        sectionBilling = findViewById(R.id.sectionBilling)
        mainScrollView = findViewById(R.id.mainScrollView)

        tvFeedbackTitle = findViewById(R.id.tvFeedbackTitle)
        tvFeedbackSubtitle = findViewById(R.id.tvFeedbackSubtitle)
        btnFeedbackWhatsApp = findViewById(R.id.btnFeedbackWhatsApp)
        btnFeedbackEmail = findViewById(R.id.btnFeedbackEmail)
        llFeedbackThread = findViewById(R.id.llFeedbackThread)
        tvFeedbackCategoryLabel = findViewById(R.id.tvFeedbackCategoryLabel)
        btnFbCatBug = findViewById(R.id.btnFbCatBug)
        btnFbCatQuestion = findViewById(R.id.btnFbCatQuestion)
        btnFbCatParse = findViewById(R.id.btnFbCatParse)
        btnFbCatIdea = findViewById(R.id.btnFbCatIdea)
        etFeedbackInput = findViewById(R.id.etFeedbackInput)
        switchFeedbackAttachLogs = findViewById(R.id.switchFeedbackAttachLogs)
        btnSendFeedback = findViewById(R.id.btnSendFeedback)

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

        switchHeroToggle.setOnCheckedChangeListener { view, checked ->
            if (isBindingFields) return@setOnCheckedChangeListener
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            config.copilotEnabled = checked
            isBindingFields = true
            switchCopilot.isChecked = checked
            isBindingFields = false
            if (!checked) {
                OfferOverlayService.dismiss(applicationContext, "copilot_paused")
            }
            BubbleService.sync(applicationContext)
            RemoteLogUploader.sendUserActionEvent(
                applicationContext,
                "CopilotToggled",
                mapOf("enabled" to checked, "via" to "hero_toggle")
            )
            refreshStatuses()
        }

        btnTabDashboard.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            syncSettingsFromInputs(includeDest = false)
            selectTab("dashboard")
            refreshStatuses()
            RemoteLogUploader.sendUserActionEvent(applicationContext, "TabSelected", mapOf("tab" to "dashboard"))
        }
        btnTabSettings.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            selectTab("settings")
            refreshStatuses()
            RemoteLogUploader.sendUserActionEvent(applicationContext, "TabSelected", mapOf("tab" to "settings"))
        }
        btnTabFeedback.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            syncSettingsFromInputs(includeDest = false)
            selectTab("feedback")
            refreshFeedbackUi(force = true)
            refreshStatuses()
            RemoteLogUploader.sendUserActionEvent(applicationContext, "TabSelected", mapOf("tab" to "feedback"))
        }
        btnTabBilling.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            syncSettingsFromInputs(includeDest = false)
            selectTab("billing")
            refreshStatuses()
            RemoteLogUploader.sendUserActionEvent(applicationContext, "TabSelected", mapOf("tab" to "billing"))
        }

        btnFbCatBug.setOnClickListener { selectFeedbackCategory("BUG") }
        btnFbCatQuestion.setOnClickListener { selectFeedbackCategory("QUESTION") }
        btnFbCatParse.setOnClickListener { selectFeedbackCategory("PARSE_ISSUE") }
        btnFbCatIdea.setOnClickListener { selectFeedbackCategory("IDEA") }
        btnSendFeedback.setOnClickListener { submitFeedbackMessage() }

        btnFilterAll.setOnClickListener { setFeedFilter("ALL") }
        btnFilterAccept.setOnClickListener { setFeedFilter("ACCEPT") }
        btnFilterMaybe.setOnClickListener { setFeedFilter("MAYBE") }
        btnFilterDecline.setOnClickListener { setFeedFilter("DECLINE") }
        btnFilterLogged.setOnClickListener { setFeedFilter("LOGGED") }

        findViewById<Button>(R.id.btnDashSimGreen).setOnClickListener { simulateScenario("GREEN") }
        findViewById<Button>(R.id.btnDashSimOrange).setOnClickListener { simulateScenario("ORANGE") }
        findViewById<Button>(R.id.btnDashSimRed).setOnClickListener { simulateScenario("RED") }
        UiMotion.attachPressScale(
            findViewById(R.id.btnDashSimGreen),
            findViewById(R.id.btnDashSimOrange),
            findViewById(R.id.btnDashSimRed),
            btnSendFeedback
        )

        findViewById<Button>(R.id.btnClearHistory).setOnClickListener {
            historyStore.clearAll()
            lastDashboardSignature = ""
            RemoteLogUploader.sendUserActionEvent(applicationContext, "HistoryCleared")
            refreshDashboardUi(force = true)
            Toast.makeText(this, "Ride history cleared", Toast.LENGTH_SHORT).show()
        }

        switchCopilot = findViewById(R.id.switchCopilot)
        switchSoundChimes = findViewById(R.id.switchSoundChimes)
        switchVoiceAlerts = findViewById(R.id.switchVoiceAlerts)
        btnAlertAll = findViewById(R.id.btnAlertAll)
        btnAlertGoodOnly = findViewById(R.id.btnAlertGoodOnly)
        btnAlertGreenOnly = findViewById(R.id.btnAlertGreenOnly)
        tvAlertFilterDesc = findViewById(R.id.tvAlertFilterDesc)
        btnPosAuto = findViewById(R.id.btnPosAuto)
        btnPosTop = findViewById(R.id.btnPosTop)
        btnPosBottom = findViewById(R.id.btnPosBottom)
        btnModeAuto = findViewById(R.id.btnModeAuto)
        btnModeDelivery = findViewById(R.id.btnModeDelivery)
        btnModeRide = findViewById(R.id.btnModeRide)
        etOverlayDurationSec = findViewById(R.id.etOverlayDurationSec)
        etDeliveryMinNetKm = findViewById(R.id.etDeliveryMinNetKm)
        etDeliveryMinNetHour = findViewById(R.id.etDeliveryMinNetHour)
        etDeliveryAvgWaitMin = findViewById(R.id.etDeliveryAvgWaitMin)
        etDeliveryMaxTripKm = findViewById(R.id.etDeliveryMaxTripKm)

        tvNotifStatus = findViewById(R.id.tvNotifStatus)
        tvNotifPill = findViewById(R.id.tvNotifPill)
        tvA11yStatus = findViewById(R.id.tvA11yStatus)
        tvA11yPill = findViewById(R.id.tvA11yPill)
        tvOverlayStatus = findViewById(R.id.tvOverlayStatus)
        tvOverlayPill = findViewById(R.id.tvOverlayPill)
        tvLocationStatus = findViewById(R.id.tvLocationStatus)
        tvLocationPill = findViewById(R.id.tvLocationPill)
        tvBatteryStatus = findViewById(R.id.tvBatteryStatus)
        tvBatteryPill = findViewById(R.id.tvBatteryPill)

        tvRemoteConfigVersion = findViewById(R.id.tvRemoteConfigVersion)
        tvTelemetryHealth = findViewById(R.id.tvTelemetryHealth)
        tvDriverProfileBanner = findViewById(R.id.tvDriverProfileBanner)
        tvSettingsProfileSummary = findViewById(R.id.tvSettingsProfileSummary)
        cardAppUpdate = findViewById(R.id.cardAppUpdate)
        tvAppUpdateTitle = findViewById(R.id.tvAppUpdateTitle)
        tvAppUpdateBody = findViewById(R.id.tvAppUpdateBody)
        btnInstallAppUpdate = findViewById(R.id.btnInstallAppUpdate)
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
        powerFeaturesUi = CopilotPowerFeaturesUi(this, config) { refreshStatuses() }
        powerFeaturesUi.attachToDashboard(sectionDashboard, cardLiveStatus)
        powerFeaturesUi.attachToSettings(sectionSettings)
        findViewById<LinearLayout>(R.id.cardPermissions).addView(powerFeaturesUi.buildOemTipsCollapsible())

        val sectionAdvancedDev = findViewById<LinearLayout>(R.id.sectionAdvancedDev)
        val btnToggleAdvancedDev = findViewById<Button>(R.id.btnToggleAdvancedDev)
        btnToggleAdvancedDev.setOnClickListener {
            val showing = sectionAdvancedDev.visibility == View.VISIBLE
            UiMotion.animateSectionToggle(sectionAdvancedDev, !showing)
            btnToggleAdvancedDev.text = if (showing) {
                "Developer options ▸"
            } else {
                "Developer options ▾"
            }
        }
        btnFixSetup.setOnClickListener {
            val intent = Intent(this, OnboardingActivity::class.java)
            intent.putExtra(OnboardingActivity.EXTRA_EDIT_MODE, true)
            intent.putExtra(OnboardingActivity.EXTRA_START_STEP, 5)
            profileEditLauncher.launch(intent)
        }

        val spinnerAppLang = findViewById<Spinner>(R.id.spinnerAppLanguage)
        val mainLangLabels = AppStrings.SUPPORTED_LANGUAGES.map { it.label }
        val mainLangAdapter = ArrayAdapter(this, R.layout.item_spinner_cockpit, mainLangLabels)
        mainLangAdapter.setDropDownViewResource(R.layout.item_spinner_dropdown_cockpit)
        spinnerAppLang.adapter = mainLangAdapter
        spinnerAppLang.setSelection(AppStrings.indexOfLang(config.appLanguage), false)
        spinnerAppLang.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val chosen = AppStrings.SUPPORTED_LANGUAGES.getOrNull(pos)?.code ?: "en"
                if (chosen != config.appLanguage) {
                    val prev = config.appLanguage
                    config.appLanguage = chosen
                    lastDashboardSignature = ""
                    RemoteLogUploader.sendUserActionEvent(
                        applicationContext,
                        "LanguageChanged",
                        mapOf("from" to prev, "to" to chosen)
                    )
                    updateAlertFilterUi()
                    updateProfitExamplePreview()
                    refreshStatuses()
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        findViewById<Button>(R.id.btnEditVehicleProfile).setOnClickListener {
            val intent = Intent(this, OnboardingActivity::class.java)
            intent.putExtra(OnboardingActivity.EXTRA_EDIT_MODE, true)
            intent.putExtra(OnboardingActivity.EXTRA_START_STEP, 2)
            profileEditLauncher.launch(intent)
        }

        etTesterAlias = findViewById(R.id.etTesterAlias)
        etLogWebhook = findViewById(R.id.etLogWebhook)
        etRemoteConfigUrl = findViewById(R.id.etRemoteConfigUrl)
        etTargetDest = findViewById(R.id.etTargetDest)
        etCurrency = findViewById(R.id.etCurrency)
        tvFuelPriceLabel = findViewById(R.id.tvFuelPriceLabel)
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

        findViewById<Button>(R.id.btnApplyDest).setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            applyManualDestination()
        }
        UiMotion.attachPressScale(findViewById(R.id.btnApplyDest))
        etTargetDest.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                applyManualDestination()
                true
            } else {
                false
            }
        }

        btnClearDest = findViewById(R.id.btnClearDest)
        btnClearDest.setOnClickListener {
            etTargetDest.setText("")
            config.targetDestination = ""
            config.targetLat = null
            config.targetLng = null
            config.currentEta = ""
            config.currentEtaMinutes = 0
            config.lastMapsCaptureChannel = ""
            config.lastMapsGeocodeStatus = ""
            MapsDestinationTracker.resetCache()
            RemoteLogUploader.sendUserActionEvent(applicationContext, "DestinationCleared")
            btnClearDest.visibility = View.GONE
            refreshStatuses()
            Toast.makeText(this, "Target destination cleared", Toast.LENGTH_SHORT).show()
        }
        etTargetDest.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                btnClearDest.visibility = if (s.isNullOrBlank()) View.GONE else View.VISIBLE
            }
        })

        btnAlertAll.setOnClickListener { setAlertFilterMode("ALL") }
        btnAlertGoodOnly.setOnClickListener { setAlertFilterMode("GOOD_ONLY") }
        btnAlertGreenOnly.setOnClickListener { setAlertFilterMode("GREEN_ONLY") }

        btnPosAuto.setOnClickListener { setOverlayPositionMode("AUTO") }
        btnPosTop.setOnClickListener { setOverlayPositionMode("TOP") }
        btnPosBottom.setOnClickListener { setOverlayPositionMode("BOTTOM") }

        btnModeAuto.setOnClickListener { setWorkMode(ConfigStore.WORK_MODE_AUTO) }
        btnModeDelivery.setOnClickListener { setWorkMode(ConfigStore.WORK_MODE_DELIVERY) }
        btnModeRide.setOnClickListener { setWorkMode(ConfigStore.WORK_MODE_RIDE) }

        attachLiveSettingsWatchers()

        tvSubscriptionStatus = findViewById(R.id.tvSubscriptionStatus)
        tvPlanSummary = findViewById(R.id.tvPlanSummary)
        btnPlanMonthly = findViewById(R.id.btnPlanMonthly)
        btnPlanYearly = findViewById(R.id.btnPlanYearly)
        etPromoCode = findViewById(R.id.etPromoCode)
        tvPromoFeedback = findViewById(R.id.tvPromoFeedback)
        btnPayNow = findViewById(R.id.btnPayNow)
        etPaymentUtr = findViewById(R.id.etPaymentUtr)
        tvBetaPromoHint = findViewById(R.id.tvBetaPromoHint)
        tvDebugLogs = findViewById(R.id.tvDebugLogs)

        loadFields()
        val initialTab = intent?.getStringExtra(EXTRA_OPEN_TAB)?.takeIf {
            it in setOf("dashboard", "settings", "feedback")
        } ?: "dashboard"
        selectTab(initialTab, animate = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            locationPermissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
        RemoteConfigManager.addListener(remoteConfigListener)
        RemoteConfigManager.getActiveConfig(applicationContext, foreground = true)

        btnPlanMonthly.setOnClickListener {
            selectedPlanYearly = false
            refreshBillingUi()
        }
        btnPlanYearly.setOnClickListener {
            selectedPlanYearly = true
            refreshBillingUi()
        }
        findViewById<Button>(R.id.btnApplyPromo).setOnClickListener { btn ->
            btn.isEnabled = false
            val billingCfg = RemoteConfigManager.getActiveConfig(applicationContext).billing
            BillingManager.applyPromoCodeRemote(
                applicationContext,
                etPromoCode.text.toString(),
                config,
                billingCfg
            ) { result ->
                btn.isEnabled = true
                if (isFinishing || isDestroyed) return@applyPromoCodeRemote
                tvPromoFeedback.setTextColor(
                    ContextCompat.getColor(this, if (result.ok) R.color.verdict_green_text else R.color.verdict_red_text)
                )
                tvPromoFeedback.text = result.message
                Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                refreshBillingUi()
                refreshStatuses()
            }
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
                val freePromo = billingCfg.promoCodes.values.firstOrNull { it.type == "free_days" && it.days > 0 }
                val betaMsg = if (freePromo != null) {
                    "Free during Beta! Enter promo code ${freePromo.code} above for ${freePromo.days} days free."
                } else {
                    "Free during Beta! Checkout will open after Beta."
                }
                Toast.makeText(this, betaMsg, Toast.LENGTH_LONG).show()
            }
        }
        findViewById<Button>(R.id.btnConfirmUtr).setOnClickListener { btn ->
            btn.isEnabled = false
            BillingManager.activateLicenseKeyRemote(
                context = applicationContext,
                rawKey = etPaymentUtr.text.toString(),
                config = config
            ) { result ->
                btn.isEnabled = true
                if (isFinishing || isDestroyed) return@activateLicenseKeyRemote
                tvPromoFeedback.setTextColor(
                    ContextCompat.getColor(this, if (result.ok) R.color.verdict_green_text else R.color.verdict_red_text)
                )
                tvPromoFeedback.text = result.message
                Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                if (result.ok) {
                    etPaymentUtr.setText("")
                    refreshBillingUi()
                    refreshStatuses()
                }
            }
        }

        switchCopilot.setOnCheckedChangeListener { _, checked ->
            if (isBindingFields) return@setOnCheckedChangeListener
            config.copilotEnabled = checked
            if (!checked) {
                OfferOverlayService.dismiss(applicationContext, "copilot_paused")
            }
            BubbleService.sync(applicationContext)
            RemoteLogUploader.sendUserActionEvent(
                applicationContext,
                "CopilotToggled",
                mapOf("enabled" to checked, "via" to "settings_switch")
            )
            refreshStatuses()
        }
        switchSoundChimes.setOnCheckedChangeListener { _, checked ->
            if (isBindingFields) return@setOnCheckedChangeListener
            config.soundChimesEnabled = checked
            RemoteLogUploader.sendUserActionEvent(applicationContext, "SoundChimesToggled", mapOf("enabled" to checked))
        }
        switchVoiceAlerts.setOnCheckedChangeListener { _, checked ->
            if (isBindingFields) return@setOnCheckedChangeListener
            config.voiceAlertsEnabled = checked
            RemoteLogUploader.sendUserActionEvent(applicationContext, "VoiceAlertsToggled", mapOf("enabled" to checked))
        }
        findViewById<Button>(R.id.btnTestGreenSound).setOnClickListener { OfferSoundPlayer.playGreen(this) }
        findViewById<Button>(R.id.btnTestOrangeSound).setOnClickListener { OfferSoundPlayer.playOrange(this) }
        findViewById<Button>(R.id.btnTestRedSound).setOnClickListener { OfferSoundPlayer.playRed(this) }

        val openNotifSettings = View.OnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        val openA11ySettings = View.OnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        val openOverlaySettings = View.OnClickListener {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        val requestLocationPerm = View.OnClickListener {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
        val openBatterySettings = View.OnClickListener {
            RemoteLogUploader.sendUserActionEvent(applicationContext, "BatterySettingsOpened")
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            runCatching { startActivity(intent) }.onFailure { openAppInfoSettings() }
        }

        findViewById<Button>(R.id.btnNotifSettings).setOnClickListener(openNotifSettings)
        findViewById<View>(R.id.rowPermNotif).setOnClickListener(openNotifSettings)
        findViewById<Button>(R.id.btnA11ySettings).setOnClickListener(openA11ySettings)
        findViewById<View>(R.id.rowPermA11y).setOnClickListener(openA11ySettings)
        findViewById<Button>(R.id.btnOverlaySettings).setOnClickListener(openOverlaySettings)
        findViewById<View>(R.id.rowPermOverlay).setOnClickListener(openOverlaySettings)
        findViewById<Button>(R.id.btnLocationPerm).setOnClickListener(requestLocationPerm)
        findViewById<View>(R.id.rowPermLocation).setOnClickListener(requestLocationPerm)
        findViewById<Button>(R.id.btnBatterySettings).setOnClickListener(openBatterySettings)
        findViewById<View>(R.id.rowPermBattery).setOnClickListener(openBatterySettings)
        findViewById<Button>(R.id.btnAppInfoSettings).setOnClickListener {
            RemoteLogUploader.sendUserActionEvent(applicationContext, "AppInfoOpened")
            openAppInfoSettings()
        }

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            saveFields()
            RemoteLogUploader.sendUserActionEvent(
                applicationContext,
                "SettingsSaved",
                config.settingsSnapshotMap() + mapOf("manual_dest_set" to config.targetDestination.isNotBlank())
            )
            lastDashboardSignature = ""
            refreshStatuses()
            Toast.makeText(this, "Settings saved ✓", Toast.LENGTH_SHORT).show()
        }
        UiMotion.attachPressScale(findViewById(R.id.btnSave))

        findViewById<Button>(R.id.btnSyncRemoteConfig).setOnClickListener { btn ->
            btn.isEnabled = false
            saveFields()
            RemoteConfigManager.forceRefresh(applicationContext, trigger = "manual") { ok, msg ->
                runOnUiThread {
                    btn.isEnabled = true
                    tvRemoteConfigVersion.text = "v${config.activeConfigVersion}"
                    Toast.makeText(this, if (ok) msg else "Sync failed: $msg", Toast.LENGTH_LONG).show()
                    refreshStatuses()
                }
            }
        }

        findViewById<Button>(R.id.btnTestWebhook).setOnClickListener { btn ->
            btn.isEnabled = false
            saveFields()
            RemoteLogUploader.sendTestLog(applicationContext) { ok, msg ->
                runOnUiThread {
                    btn.isEnabled = true
                    updateTelemetryHealthUi()
                    Toast.makeText(
                        this,
                        if (ok) "Test log sent ($msg)" else "Log queued/failed: $msg",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        findViewById<Button>(R.id.btnSendDiagnostics).setOnClickListener { btn ->
            btn.isEnabled = false
            saveFields()
            RemoteLogUploader.sendDiagnosticsBundle(applicationContext, trigger = "settings_button") { ok, msg ->
                runOnUiThread {
                    btn.isEnabled = true
                    updateTelemetryHealthUi()
                    Toast.makeText(
                        this,
                        if (ok) "Full diagnostics uploaded ($msg)" else "Saved to offline queue: $msg",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        findViewById<Button>(R.id.btnPreviewAnnouncement).setOnClickListener {
            AnnouncementNotifier.showLocalPreviewModal(this)
        }

        findViewById<Button>(R.id.btnSimulateAccept).setOnClickListener {
            saveFields()
            simulateScenario("GREEN")
        }

        findViewById<Button>(R.id.btnSimulateDecline).setOnClickListener {
            saveFields()
            simulateScenario("RED")
        }

        findViewById<Button>(R.id.btnCopyDebug).setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val fullDiag = RemoteLogUploader.buildShareableDiagnosticsText(applicationContext)
            cm.setPrimaryClip(ClipData.newPlainText("TaferDiagnostics", fullDiag))
            Toast.makeText(this, "Diagnostics & logs copied", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnShareDebug).setOnClickListener {
            val fullDiag = RemoteLogUploader.buildShareableDiagnosticsText(applicationContext)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Tafer Beta Diagnostics (${config.testerAlias})")
                putExtra(Intent.EXTRA_TEXT, fullDiag)
            }
            runCatching { startActivity(Intent.createChooser(share, "Share Tafer Diagnostics")) }
        }

        findViewById<Button>(R.id.btnClearDebug).setOnClickListener {
            config.clearDebugLogs()
            tvDebugLogs.text = config.debugLogs
        }
    }

    override fun onDestroy() {
        RemoteConfigManager.removeListener(remoteConfigListener)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        if (reloadFieldsOnResume) {
            loadFields()
            reloadFieldsOnResume = false
        }
        RemoteConfigManager.getActiveConfig(applicationContext, foreground = true)
        BillingManager.syncLicenseStatusAsync(applicationContext) { changed ->
            if (changed && !isFinishing && !isDestroyed) {
                refreshBillingUi()
                refreshStatuses()
            }
        }
        RemoteLogUploader.flushQueueAsync(applicationContext)
        BubbleService.sync(applicationContext)
        refreshStatuses()
        liveRefreshHandler.removeCallbacks(liveRefreshRunnable)
        liveRefreshHandler.postDelayed(liveRefreshRunnable, 5_000L)
    }

    override fun onPause() {
        super.onPause()
        syncSettingsFromInputs(includeDest = false)
        liveRefreshHandler.removeCallbacks(liveRefreshRunnable)
    }

    private fun openAppInfoSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        )
        runCatching { startActivity(intent) }
    }

    private fun setAlertFilterMode(mode: String) {
        config.alertFilterMode = mode
        RemoteLogUploader.sendUserActionEvent(applicationContext, "AlertFilterChanged", mapOf("mode" to mode))
        updateAlertFilterUi()
        refreshStatuses()
    }

    private fun setOverlayPositionMode(mode: String) {
        config.overlayPositionMode = mode
        RemoteLogUploader.sendUserActionEvent(applicationContext, "OverlayPositionChanged", mapOf("position" to mode))
        updateOverlayPositionUi()
    }

    private fun setWorkMode(mode: String) {
        config.workMode = mode
        RemoteLogUploader.sendUserActionEvent(applicationContext, "WorkModeChanged", mapOf("work_mode" to mode))
        updateWorkModeUi()
        refreshStatuses()
    }

    private fun updateWorkModeUi() {
        val active = config.workMode
        val pills = listOf(
            btnModeAuto to ConfigStore.WORK_MODE_AUTO,
            btnModeDelivery to ConfigStore.WORK_MODE_DELIVERY,
            btnModeRide to ConfigStore.WORK_MODE_RIDE
        )
        for ((btn, key) in pills) {
            if (key == active) {
                btn.setBackgroundResource(R.drawable.bg_pill_active)
                btn.setTextColor(ContextCompat.getColor(this, R.color.on_primary))
            } else {
                btn.setBackgroundResource(android.R.color.transparent)
                btn.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            }
        }
    }

    private fun attachLiveSettingsWatchers() {
        val liveWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isBindingFields) return
                syncSettingsFromInputs(includeDest = false)
                updateProfitExamplePreview()
                lastDashboardSignature = ""
            }
        }
        listOf(
            etCurrency, etFuelCost, etCommission, etMinNetKm, etMinNetHour,
            etMaxDetour, etMaxExtraTargetMin, etMaxPickupKm, etMaxTripKm, etMaxDurationMin,
            etOverlayDurationSec, etTomTomApiKey, etTesterAlias, etLogWebhook, etRemoteConfigUrl,
            etDeliveryMinNetKm, etDeliveryMinNetHour, etDeliveryAvgWaitMin, etDeliveryMaxTripKm
        ).forEach { it.addTextChangedListener(liveWatcher) }
    }

    private fun syncSettingsFromInputs(includeDest: Boolean) {
        val activeCfg = RemoteConfigManager.getActiveConfig(applicationContext)
        val rawAlias = etTesterAlias.text.toString().trim()
        if (rawAlias.isNotEmpty() && rawAlias != config.testerAlias) {
            config.testerAlias = rawAlias
        }

        val rawWebhook = etLogWebhook.text.toString().trim()
        val remoteWebhook = activeCfg.telemetry.logWebhookUrl.trim()
        if (rawWebhook.isEmpty() || rawWebhook == BuildConfig.DEFAULT_LOG_WEBHOOK || (remoteWebhook.isNotEmpty() && rawWebhook == remoteWebhook)) {
            if (config.customLogWebhookUrl.isNotEmpty()) config.customLogWebhookUrl = ""
        } else if (rawWebhook.startsWith("http://") || rawWebhook.startsWith("https://")) {
            config.customLogWebhookUrl = rawWebhook
        }

        val rawConfigUrl = etRemoteConfigUrl.text.toString().trim()
        if (rawConfigUrl.isEmpty() || rawConfigUrl == BuildConfig.DEFAULT_REMOTE_CONFIG_URL) {
            config.remoteConfigUrl = ""
        } else if (rawConfigUrl.startsWith("http://") || rawConfigUrl.startsWith("https://")) {
            config.remoteConfigUrl = rawConfigUrl
        }

        etCurrency.text.toString().trim().takeIf { it.isNotEmpty() }?.let { config.currencySymbol = it }
        etFuelCost.text.toString().toDoubleOrNull()?.let { fuelPrice ->
            if (fuelPrice >= 0.0) {
                config.fuelUnitPrice = fuelPrice
                config.fuelCostPerKm = VehicleCatalog.computeFuelCostPerKm(
                    mileage = effectiveVehicleMileage(),
                    fuelPrice = fuelPrice,
                    fallback = config.fuelCostPerKm
                )
            }
        }
        etCommission.text.toString().toDoubleOrNull()?.let { if (it in 0.0..60.0) config.commissionPercent = it }
        etMinNetKm.text.toString().toDoubleOrNull()?.let { if (it >= 0.5) config.minNetPerKm = it }
        etMaxDetour.text.toString().toDoubleOrNull()?.let { if (it >= 0.2) config.maxDetourKm = it }
        etMinNetHour.text.toString().toDoubleOrNull()?.let { if (it >= 0.0) config.minNetPerHour = it }
        etMaxPickupKm.text.toString().toDoubleOrNull()?.let { if (it >= 0.3) config.maxPickupKm = it }
        etMaxTripKm.text.toString().toDoubleOrNull()?.let { if (it >= 1.0) config.maxTripKm = it }
        etMaxDurationMin.text.toString().toIntOrNull()?.let { if (it >= 5) config.maxDurationMin = it }
        etMaxExtraTargetMin.text.toString().toIntOrNull()?.let { if (it >= 1) config.maxExtraTargetMin = it }
        etOverlayDurationSec.text.toString().toIntOrNull()?.let { if (it in 4..45) config.overlayDurationSec = it }
        etDeliveryMinNetKm.text.toString().toDoubleOrNull()?.let { if (it >= 0.5) config.deliveryMinNetPerKm = it }
        etDeliveryMinNetHour.text.toString().toDoubleOrNull()?.let { if (it >= 0.0) config.deliveryMinNetPerHour = it }
        etDeliveryAvgWaitMin.text.toString().toIntOrNull()?.let { if (it in 0..40) config.deliveryAvgWaitMin = it }
        etDeliveryMaxTripKm.text.toString().toDoubleOrNull()?.let { if (it >= 1.0) config.deliveryMaxTripKm = it }
        config.tomtomApiKey = etTomTomApiKey.text.toString().trim()

        if (includeDest) {
            val dest = etTargetDest.text.toString().trim()
            if (dest != config.targetDestination) {
                config.targetDestination = dest
                if (dest.isNotBlank()) {
                    config.targetLat = null
                    config.targetLng = null
                    config.lastMapsCaptureChannel = "manual"
                    config.lastMapsGeocodeStatus = "pending"
                    config.lastMapsUpdatedMs = System.currentTimeMillis()
                    geocodeManualDestinationAsync(dest)
                } else {
                    config.targetLat = null
                    config.targetLng = null
                    config.lastMapsCaptureChannel = ""
                    config.lastMapsGeocodeStatus = ""
                }
            }
        }
    }

    private fun loadFields() {
        isBindingFields = true
        try {
            val activeCfg = RemoteConfigManager.getActiveConfig(applicationContext)
            switchHeroToggle.isChecked = config.copilotEnabled
            switchCopilot.isChecked = config.copilotEnabled
            switchSoundChimes.isChecked = config.soundChimesEnabled
            switchVoiceAlerts.isChecked = config.voiceAlertsEnabled
            etTesterAlias.setText(config.testerAlias)
            etLogWebhook.setText(config.resolveEffectiveWebhookUrl(activeCfg))
            etRemoteConfigUrl.setText(config.remoteConfigUrl)
            etTargetDest.setText(config.targetDestination)
            btnClearDest.visibility = if (config.targetDestination.isBlank()) View.GONE else View.VISIBLE
            etCurrency.setText(config.currencySymbol)
            val fuelType = FuelType.fromName(config.vehicleFuelType)
            tvFuelPriceLabel.text = when (fuelType) {
                FuelType.CNG -> "CNG price / kg"
                FuelType.DIESEL -> "Diesel price / L"
                FuelType.ELECTRIC -> "Full charge cost"
                FuelType.PETROL -> "Fuel price / L"
            }
            etFuelCost.setText(formatCleanDecimal(effectiveFuelUnitPrice()))
            etCommission.setText(formatCleanDecimal(config.commissionPercent))
            etMinNetKm.setText(formatCleanDecimal(config.minNetPerKm))
            etMaxDetour.setText(formatCleanDecimal(config.maxDetourKm))
            etMinNetHour.setText(formatCleanDecimal(config.minNetPerHour))
            etMaxPickupKm.setText(formatCleanDecimal(config.maxPickupKm))
            etMaxTripKm.setText(formatCleanDecimal(config.maxTripKm))
            etMaxDurationMin.setText(config.maxDurationMin.toString())
            etMaxExtraTargetMin.setText(config.maxExtraTargetMin.toString())
            etOverlayDurationSec.setText(config.overlayDurationSec.toString())
            etDeliveryMinNetKm.setText(formatCleanDecimal(config.deliveryMinNetPerKm))
            etDeliveryMinNetHour.setText(formatCleanDecimal(config.deliveryMinNetPerHour))
            etDeliveryAvgWaitMin.setText(config.deliveryAvgWaitMin.toString())
            etDeliveryMaxTripKm.setText(formatCleanDecimal(config.deliveryMaxTripKm))
            etTomTomApiKey.setText(config.tomtomApiKey)
            updateAlertFilterUi()
            updateOverlayPositionUi()
            updateWorkModeUi()
            updateProfitExamplePreview()
            updateTelemetryHealthUi()
            tvDebugLogs.text = config.debugLogs
            tvRemoteConfigVersion.text = "v${config.activeConfigVersion}"
            val namePart = config.driverFirstName.ifBlank { "Driver" }
            val modelPart = config.vehicleModelName.ifBlank { VehicleCategory.fromName(config.vehicleCategory).label }
            val fuelPart = FuelType.fromName(config.vehicleFuelType).label
            tvDriverProfileBanner.text = "$namePart — $modelPart"
            tvSettingsProfileSummary.text = "$namePart, ${config.driverPhone.ifBlank { "no phone" }} — $modelPart ($fuelPart)"
        } finally {
            isBindingFields = false
        }
    }

    private fun applyManualDestination() {
        val dest = etTargetDest.text.toString().trim()
        config.targetDestination = dest
        config.targetLat = null
        config.targetLng = null
        config.currentEta = ""
        config.currentEtaMinutes = 0
        config.lastMapsCaptureChannel = if (dest.isNotBlank()) "manual" else ""
        config.lastMapsGeocodeStatus = if (dest.isNotBlank()) "pending" else ""
        config.lastMapsUpdatedMs = if (dest.isNotBlank()) System.currentTimeMillis() else 0L
        MapsDestinationTracker.markManualDestination(dest)
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(etTargetDest.windowToken, 0)
        etTargetDest.clearFocus()
        if (dest.isNotBlank()) {
            geocodeManualDestinationAsync(dest)
            Toast.makeText(this, "Destination set: $dest", Toast.LENGTH_SHORT).show()
        } else {
            RemoteLogUploader.sendUserActionEvent(applicationContext, "DestinationCleared")
            Toast.makeText(this, "Destination cleared", Toast.LENGTH_SHORT).show()
        }
        refreshStatuses()
    }

    private fun geocodeManualDestinationAsync(dest: String) {
        executor.execute {
            val point = GeoHelper.geocodeAddress(applicationContext, dest)
            if (config.targetDestination == dest) {
                if (point != null) {
                    config.targetLat = point.lat
                    config.targetLng = point.lng
                    config.lastMapsGeocodeStatus = "ok"
                } else {
                    config.lastMapsGeocodeStatus = "failed"
                }
                RemoteLogUploader.sendUserActionEvent(
                    applicationContext,
                    "ManualDestinationSet",
                    mapOf(
                        "destination" to dest,
                        "geocode_ok" to (point != null),
                        "lat" to point?.lat,
                        "lng" to point?.lng
                    )
                )
                runOnUiThread { refreshStatuses() }
            }
        }
    }

    private fun saveFields() {
        syncSettingsFromInputs(includeDest = true)
        updateProfitExamplePreview()
        updateTelemetryHealthUi()
    }

    private fun currentVehiclePreset(): VehicleModelPreset {
        return VehicleCatalog.findById(config.vehicleModelId)
            ?: VehicleCatalog.customPresetFor(
                VehicleCategory.fromName(config.vehicleCategory),
                FuelType.fromName(config.vehicleFuelType)
            )
    }

    private fun effectiveVehicleMileage(): Double =
        config.vehicleMileage.takeIf { it > 0.0 } ?: currentVehiclePreset().defaultMileage

    private fun effectiveFuelUnitPrice(): Double {
        if (config.fuelUnitPrice > 0.0) return config.fuelUnitPrice
        val mileage = effectiveVehicleMileage()
        if (config.fuelCostPerKm > 0.0 && mileage > 0.0) {
            return Math.round(config.fuelCostPerKm * mileage * 10.0) / 10.0
        }
        return currentVehiclePreset().defaultFuelPrice
    }

    private fun formatCleanDecimal(value: Double): String {
        val rounded = Math.round(value * 100.0) / 100.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toLong().toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    private fun updateProfitExamplePreview() {
        val activeCfg = RemoteConfigManager.getActiveConfig(applicationContext)
        val cur = etCurrency.text.toString().trim().ifEmpty { config.currencySymbol }
        val fuelPriceInput = etFuelCost.text.toString().toDoubleOrNull()
        val fuel = if (fuelPriceInput != null && fuelPriceInput >= 0.0) {
            VehicleCatalog.computeFuelCostPerKm(effectiveVehicleMileage(), fuelPriceInput, config.fuelCostPerKm)
        } else {
            config.fuelCostPerKm
        }
        val comm = etCommission.text.toString().toDoubleOrNull() ?: config.commissionPercent
        val minKm = etMinNetKm.text.toString().toDoubleOrNull() ?: config.minNetPerKm
        val minHr = etMinNetHour.text.toString().toDoubleOrNull() ?: config.minNetPerHour
        val maxDetour = etMaxDetour.text.toString().toDoubleOrNull() ?: config.maxDetourKm
        val maxPickup = etMaxPickupKm.text.toString().toDoubleOrNull() ?: config.maxPickupKm
        val maxTrip = etMaxTripKm.text.toString().toDoubleOrNull() ?: config.maxTripKm
        val maxDur = etMaxDurationMin.text.toString().toIntOrNull() ?: config.maxDurationMin

        val sampleOffer = ParsedRideOffer(
            platform = "Sample",
            fareAmount = 150.0,
            currencySymbol = cur,
            pickupKm = 0.5,
            tripKm = 6.5,
            pickupLocation = null,
            dropLocation = null,
            durationMin = 20
        )
        val tuning = activeCfg.tuning
        val liveSettings = CopilotSettings(
            currencySymbol = cur,
            fuelCostPerKm = fuel,
            commissionPercent = comm,
            minNetPerKm = minKm,
            maxDetourKm = maxDetour,
            targetDestination = config.targetDestination,
            targetPoint = null,
            minNetPerHour = minHr,
            maxPickupKm = maxPickup,
            maxTripKm = maxTrip,
            maxDurationMin = maxDur,
            maybePayRatio = tuning.maybePayRatio,
            maybeHourlyRatio = tuning.maybeHourlyRatio,
            maybeDetourMultiplier = tuning.maybeDetourMultiplier,
            appLanguage = config.appLanguage
        )
        val eval = RouteAndProfitCalculator.evaluate(sampleOffer, liveSettings, null, null)
        val netPerKmR = (eval.netPerKm * 10.0).roundToInt() / 10.0
        val hrPart = eval.netPerHour?.let { " · $cur${it.roundToInt()}/h" } ?: ""
        val badge = AppStrings.verdictHeadlineWord(config.appLanguage, eval.verdict)
        tvProfitCalcPreview.text =
            "Live check: $cur${sampleOffer.fareAmount.toInt()} · 7 km · 20m → Net $cur${eval.netProfit.roundToInt()} ($cur$netPerKmR/km$hrPart) · $badge"
    }

    private fun setFeedFilter(filter: String) {
        activeFeedFilter = filter
        feedExpandedLimit = 10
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
                btn.setTextColor(ContextCompat.getColor(this, R.color.on_primary))
            } else {
                btn.setBackgroundResource(R.drawable.bg_chip_unselected)
                btn.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            }
        }
        refreshDashboardUi(force = true)
    }

    private fun simulateScenario(scenario: String) {
        syncSettingsFromInputs(includeDest = false)
        OfferScenarioSimulator.simulate(
            activity = this,
            config = config,
            historyStore = historyStore,
            scenario = scenario,
            onDecisionUpdated = {},
            onDashboardChanged = { refreshDashboardUi(force = true) }
        )
    }

    private fun setPermRowState(pill: TextView, actionBtn: View, ok: Boolean, optional: Boolean = false) {
        when {
            ok -> {
                pill.text = "Active"
                pill.background = null
                pill.setPadding(0, 0, 0, 0)
                pill.setTextColor(ContextCompat.getColor(this, R.color.text_muted))
                actionBtn.visibility = View.GONE
            }
            optional -> {
                val dp = resources.displayMetrics.density
                pill.text = "Optional"
                pill.setBackgroundResource(R.drawable.bg_badge_amber)
                pill.setPadding((10 * dp).roundToInt(), (3 * dp).roundToInt(), (10 * dp).roundToInt(), (3 * dp).roundToInt())
                pill.setTextColor(ContextCompat.getColor(this, R.color.verdict_amber_text))
                actionBtn.visibility = View.VISIBLE
            }
            else -> {
                val dp = resources.displayMetrics.density
                pill.text = "Required"
                pill.setBackgroundResource(R.drawable.bg_badge_red)
                pill.setPadding((10 * dp).roundToInt(), (3 * dp).roundToInt(), (10 * dp).roundToInt(), (3 * dp).roundToInt())
                pill.setTextColor(ContextCompat.getColor(this, R.color.verdict_red_text))
                actionBtn.visibility = View.VISIBLE
            }
        }
    }

    private fun updateTelemetryHealthUi() {
        val queued = RemoteLogUploader.pendingQueueCount(applicationContext)
        val sent = config.totalLogsSentCount
        tvTelemetryHealth.text = "Telemetry: Sent $sent, Queued $queued, ${config.lastLogSyncStatus}"
    }

    private fun refreshStatuses() {
        val lang = config.appLanguage
        val notifOk = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        tvNotifStatus.text = "Notifications (Maps & offers)"
        setPermRowState(tvNotifPill, findViewById(R.id.btnNotifSettings), notifOk)

        val a11yOk = isAccessibilityEnabled()
        tvA11yStatus.text = "Offer reader (read-only)"
        setPermRowState(tvA11yPill, findViewById(R.id.btnA11ySettings), a11yOk)

        val overlayOk = Settings.canDrawOverlays(this)
        tvOverlayStatus.text = "Offer card (overlay)"
        setPermRowState(tvOverlayPill, findViewById(R.id.btnOverlaySettings), overlayOk)

        val locOk = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        tvLocationStatus.text = "Location (GPS accuracy)"
        setPermRowState(tvLocationPill, findViewById(R.id.btnLocationPerm), locOk, optional = true)

        val batteryOk = RemoteLogUploader.isIgnoringBatteryOpt(applicationContext)
        tvBatteryStatus.text = "Unrestricted battery"
        if (::powerFeaturesUi.isInitialized) {
            powerFeaturesUi.refreshDashboardCard()
        }
        setPermRowState(tvBatteryPill, findViewById(R.id.btnBatterySettings), batteryOk, optional = true)

        if (switchHeroToggle.isChecked != config.copilotEnabled) {
            isBindingFields = true
            switchHeroToggle.isChecked = config.copilotEnabled
            isBindingFields = false
        }

        val grantedCount = listOf(notifOk, a11yOk, overlayOk).count { it }
        val activeCfgNow = RemoteConfigManager.getActiveConfig(applicationContext)

        InAppUpdateManager.bindInAppUpdateUi(
            activity = this,
            update = activeCfgNow.appUpdate,
            cardView = cardAppUpdate,
            titleTv = tvAppUpdateTitle,
            bodyTv = tvAppUpdateBody,
            installBtn = btnInstallAppUpdate,
            allowAutoModal = true
        )

        AnnouncementNotifier.bindInAppUi(
            activity = this,
            parserConfig = activeCfgNow,
            bannerCard = cardAnnouncement,
            titleTv = tvAnnouncementTitle,
            bodyTv = tvAnnouncementBody,
            ctaBtn = btnAnnouncementCta,
            dismissBtn = btnDismissAnnouncement,
            allowModal = true,
            onChanged = { refreshStatuses() }
        )

        val billingCfgNow = activeCfgNow.billing
        val accessNow = BillingManager.getAccessStatus(config, billingCfgNow)
        val todayStatsNow = RideHistoryStore.computeStats(historyStore.getAll(), RideHistoryStore.startOfTodayMs())
        RemoteLogUploader.sendAppSessionEvent(
            context = applicationContext,
            screen = "MainActivity",
            permNotif = notifOk,
            permA11y = a11yOk,
            permOverlay = overlayOk,
            permLocation = locOk,
            subscriptionState = accessNow.state.name,
            daysRemaining = accessNow.daysRemaining,
            todayStats = todayStatsNow
        )

        val fbCfgNow = activeCfgNow.feedbackChannel
        btnTabFeedback.visibility = if (fbCfgNow.enabled) View.VISIBLE else View.GONE
        val matchingRepliesNow = fbCfgNow.repliesFor(config.installId, config.testerAlias, config.driverPhone)
        val unreadReplies = matchingRepliesNow.count {
            !it.id.startsWith("welcome_", ignoreCase = true) && it.id !in feedbackStore.seenReplyIds()
        }
        btnTabFeedback.text = if (unreadReplies > 0 && activeTabName != "feedback") {
            "${AppStrings.tabFeedback(lang)} •"
        } else {
            AppStrings.tabFeedback(lang)
        }
        if (lang != lastAppliedLang) {
            lastAppliedLang = lang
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
            findViewById<TextView>(R.id.tvDestSectionTitle).text = AppStrings.destSectionTitle(lang)
            etTargetDest.hint = AppStrings.destHint(lang)
            findViewById<Button>(R.id.btnApplyDest).text = AppStrings.btnSetDest(lang)
            findViewById<Button>(R.id.btnDashSimGreen).text = AppStrings.simAccept(lang)
            findViewById<Button>(R.id.btnDashSimOrange).text = AppStrings.simMaybe(lang)
            findViewById<Button>(R.id.btnDashSimRed).text = AppStrings.simSkip(lang)
            btnFilterAll.text = AppStrings.chipAll(lang)
            btnFilterAccept.text = AppStrings.simAccept(lang)
            btnFilterMaybe.text = AppStrings.simMaybe(lang)
            btnFilterDecline.text = AppStrings.simSkip(lang)
            btnFilterLogged.text = AppStrings.chipLogged(lang)
            findViewById<TextView>(R.id.tvSettingsQuickTitle).text = AppStrings.settingsQuickTitle(lang)
            findViewById<TextView>(R.id.tvSettingsProfileTitle).text = AppStrings.settingsProfileTitle(lang)
            findViewById<TextView>(R.id.tvSettingsProfitTitle).text = AppStrings.settingsProfitTitle(lang)
            findViewById<TextView>(R.id.tvSettingsRouteTitle).text = AppStrings.settingsRouteTitle(lang)
            findViewById<TextView>(R.id.tvSettingsPermissionsTitle).text = AppStrings.settingsPermissionsTitle(lang)
            findViewById<Button>(R.id.btnSave).text = AppStrings.btnSaveSettings(lang)
            findViewById<Button>(R.id.btnEditVehicleProfile).text = AppStrings.btnEditProfile(lang)
            findViewById<Button>(R.id.btnClearHistory).text = AppStrings.btnClear(lang)
            btnFixSetup.text = AppStrings.btnCompleteSetup(lang)
            btnAlertAll.text = AppStrings.chipAll(lang)
            btnAlertGoodOnly.text = AppStrings.alertFilterGoodOnly(lang)
            btnAlertGreenOnly.text = AppStrings.alertFilterGreenOnly(lang)
        }
        tvAlertFilterDesc.text = AppStrings.alertFilterDesc(lang, config.alertFilterMode)

        if (!etTargetDest.hasFocus() && etTargetDest.text.toString() != config.targetDestination) {
            etTargetDest.setText(config.targetDestination)
        }

        val spLang = findViewById<Spinner>(R.id.spinnerAppLanguage)
        val wantIdx = AppStrings.indexOfLang(lang)
        if (spLang.selectedItemPosition != wantIdx) {
            spLang.setSelection(wantIdx, false)
        }

        if (accessNow.state == SubscriptionState.EXPIRED) {
            cardLiveStatus.setBackgroundResource(R.drawable.bg_card_red_soft)
            tvLiveStatusTitle.setTextColor(ContextCompat.getColor(this, R.color.verdict_red_text))
            tvLiveStatusTitle.text = AppStrings.accessPaused(lang)
            tvLiveMapsDest.setTextColor(ContextCompat.getColor(this, R.color.verdict_red_sub))
            tvLiveMapsDest.text = accessNow.label
            tvLiveFilterRule.visibility = View.GONE
            btnFixSetup.visibility = View.GONE
        } else if (!config.copilotEnabled) {
            cardLiveStatus.setBackgroundResource(R.drawable.bg_card_white)
            tvLiveStatusTitle.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            tvLiveStatusTitle.text = AppStrings.copilotPaused(lang)
            tvLiveMapsDest.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            tvLiveMapsDest.text = AppStrings.copilotPausedDesc(lang)
            tvLiveFilterRule.visibility = View.GONE
            btnFixSetup.visibility = View.GONE
        } else if (grantedCount < 3) {
            cardLiveStatus.setBackgroundResource(R.drawable.bg_card_amber_soft)
            tvLiveStatusTitle.setTextColor(ContextCompat.getColor(this, R.color.verdict_amber_text))
            tvLiveStatusTitle.text = AppStrings.setupIncomplete(lang, grantedCount)
            tvLiveMapsDest.setTextColor(ContextCompat.getColor(this, R.color.verdict_amber_sub))
            tvLiveMapsDest.text = AppStrings.setupIncompleteDesc(lang)
            tvLiveFilterRule.visibility = View.GONE
            btnFixSetup.visibility = View.VISIBLE
        } else {
            cardLiveStatus.setBackgroundResource(R.drawable.bg_card_green_soft)
            tvLiveStatusTitle.setTextColor(ContextCompat.getColor(this, R.color.verdict_green_text))
            val installedApps = OemSetupHelper.detectInstalledDriverApps(
                applicationContext,
                RemoteConfigManager.getActiveConfig(applicationContext)
            )
            tvLiveStatusTitle.text = if (installedApps.isNotEmpty()) {
                val shown = installedApps.take(2).joinToString(", ")
                val extra = if (installedApps.size > 2) " +${installedApps.size - 2}" else ""
                "Active — watching $shown$extra & Maps"
            } else {
                "Active — watching Maps"
            }
            tvLiveMapsDest.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            val hasDest = config.targetDestination.isNotBlank()
            val hasGps = config.targetLat != null && config.targetLng != null
            val etaPart = config.currentEta.takeIf { it.isNotBlank() }?.let { " (ETA $it)" } ?: ""
            tvLiveMapsDest.text = if (hasDest) {
                val gpsWarning = when {
                    hasGps -> ""
                    config.lastMapsGeocodeStatus == "failed" -> " (location unavailable)"
                    else -> " (location pending)"
                }
                "Maps: ${config.targetDestination}$etaPart$gpsWarning"
            } else {
                AppStrings.mapsWaiting(lang)
            }
            val filterLabel = when (config.alertFilterMode) {
                "GREEN_ONLY" -> AppStrings.alertFilterGreenOnly(lang)
                "GOOD_ONLY" -> AppStrings.alertFilterGoodOnly(lang)
                else -> AppStrings.chipAll(lang)
            }
            tvLiveFilterRule.visibility = View.VISIBLE
            tvLiveFilterRule.setTextColor(ContextCompat.getColor(this, R.color.verdict_green_sub))
            tvLiveFilterRule.text = AppStrings.filterPrefix(lang, filterLabel, config.maxDetourKm, config.maxExtraTargetMin)
            btnFixSetup.visibility = View.GONE
        }

        tvRemoteConfigVersion.text = "v${config.activeConfigVersion}"
        updateTelemetryHealthUi()
        val logsText = config.debugLogs
        if (logsText != lastDebugLogsText) {
            lastDebugLogsText = logsText
            tvDebugLogs.text = logsText
        }
        refreshBillingUi()
        refreshDashboardUi(force = false)
        refreshFeedbackUi(force = false)
    }

    private fun selectTab(tab: String, animate: Boolean = true) {
        val changed = tab != activeTabName
        activeTabName = tab
        sectionDashboard.visibility = if (tab == "dashboard") View.VISIBLE else View.GONE
        sectionSettings.visibility = if (tab == "settings") View.VISIBLE else View.GONE
        sectionFeedback.visibility = if (tab == "feedback") View.VISIBLE else View.GONE
        sectionBilling.visibility = View.GONE

        if (animate && changed) {
            mainScrollView?.scrollTo(0, 0)
            val targetSection = when (tab) {
                "settings" -> sectionSettings
                "feedback" -> sectionFeedback
                else -> sectionDashboard
            }
            UiMotion.animateTabEnter(targetSection)
        }

        val activeColor = ContextCompat.getColor(this, R.color.text_primary)
        val inactiveColor = ContextCompat.getColor(this, R.color.text_muted)
        val tabs = listOf(
            btnTabDashboard to (tab == "dashboard"),
            btnTabSettings to (tab == "settings"),
            btnTabFeedback to (tab == "feedback"),
            btnTabBilling to (tab == "billing")
        )
        for ((btn, active) in tabs) {
            val c = if (active) activeColor else inactiveColor
            btn.setTextColor(c)
            btn.compoundDrawableTintList = ColorStateList.valueOf(c)
            btn.setBackgroundResource(if (active) R.drawable.bg_nav_pill_active else android.R.color.transparent)
        }
    }

    private fun selectFeedbackCategory(category: String) {
        selectedFeedbackCategory = category
        val chips = listOf(
            btnFbCatBug to "BUG",
            btnFbCatQuestion to "QUESTION",
            btnFbCatParse to "PARSE_ISSUE",
            btnFbCatIdea to "IDEA"
        )
        for ((btn, key) in chips) {
            if (key == category) {
                btn.setBackgroundResource(R.drawable.bg_chip_selected)
                btn.setTextColor(ContextCompat.getColor(this, R.color.on_primary))
            } else {
                btn.setBackgroundResource(R.drawable.bg_chip_unselected)
                btn.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            }
        }
    }

    private fun submitFeedbackMessage() {
        val text = etFeedbackInput.text.toString().trim()
        val lang = config.appLanguage
        if (text.length < 3) {
            Toast.makeText(this, "Please write a short message before sending.", Toast.LENGTH_SHORT).show()
            return
        }

        val includeLogs = switchFeedbackAttachLogs.isChecked
        btnSendFeedback.isEnabled = false
        btnSendFeedback.text = "Sending..."
        val saved = feedbackStore.addSentMessage(
            category = selectedFeedbackCategory,
            body = text,
            includedLogs = includeLogs
        )
        etFeedbackInput.setText("")
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(etFeedbackInput.windowToken, 0)
        refreshFeedbackUi(force = true)

        RemoteLogUploader.sendFeedbackMessage(
            context = applicationContext,
            feedbackId = saved.id,
            category = saved.category,
            message = saved.body,
            includeLogs = includeLogs
        ) { ok, _ ->
            if (ok) {
                feedbackStore.markDelivered(saved.id)
            }
            runOnUiThread {
                btnSendFeedback.isEnabled = true
                btnSendFeedback.text = AppStrings.feedbackSendBtn(lang)
                refreshFeedbackUi(force = true)
                val feedbackToast = if (ok) {
                    AppStrings.feedbackSentToast(lang)
                } else {
                    AppStrings.feedbackOfflineToast(lang)
                }
                Toast.makeText(this, feedbackToast, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun refreshFeedbackUi(force: Boolean = false) {
        val lang = config.appLanguage
        val fbCfg = RemoteConfigManager.getActiveConfig(applicationContext).feedbackChannel
        val matchingReplies = fbCfg.repliesFor(config.installId, config.testerAlias, config.driverPhone)

        if (activeTabName == "feedback" && matchingReplies.isNotEmpty()) {
            feedbackStore.markRepliesSeen(matchingReplies.map { it.id })
        }

        val sentList = feedbackStore.getSentMessages()
        val sig = "$lang|${fbCfg.title}|${fbCfg.whatsappPhone}|${fbCfg.supportEmail}|${matchingReplies.joinToString(",") { it.id }}|${sentList.joinToString(",") { "${it.id}:${it.delivered}" }}"
        if (!force && sig == lastFeedbackSignature) return
        lastFeedbackSignature = sig

        tvFeedbackTitle.text = fbCfg.title
        tvFeedbackSubtitle.text = fbCfg.subtitle
        tvFeedbackCategoryLabel.text = AppStrings.feedbackTopicLabel(lang)
        btnFbCatBug.text = AppStrings.feedbackCatBug(lang)
        btnFbCatQuestion.text = AppStrings.feedbackCatQuestion(lang)
        btnFbCatParse.text = AppStrings.feedbackCatParse(lang)
        btnFbCatIdea.text = AppStrings.feedbackCatIdea(lang)
        etFeedbackInput.hint = AppStrings.feedbackInputHint(lang)
        switchFeedbackAttachLogs.text = AppStrings.feedbackAttachLogs(lang)
        btnSendFeedback.text = AppStrings.feedbackSendBtn(lang)

        val waUrl = fbCfg.buildWhatsAppUrl(lang, config.driverFirstName, BuildConfig.VERSION_NAME)
        if (waUrl.isNotBlank()) {
            btnFeedbackWhatsApp.visibility = View.VISIBLE
            btnFeedbackWhatsApp.text = AppStrings.feedbackWhatsAppBtn(lang)
            btnFeedbackWhatsApp.setOnClickListener {
                RemoteLogUploader.sendUserActionEvent(applicationContext, "FeedbackWhatsAppOpened")
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)))
                }.onFailure {
                    Toast.makeText(this, "Could not open WhatsApp", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            btnFeedbackWhatsApp.visibility = View.GONE
        }

        if (fbCfg.supportEmail.isNotBlank()) {
            btnFeedbackEmail.visibility = View.VISIBLE
            btnFeedbackEmail.text = "Email (${fbCfg.supportEmail})"
            btnFeedbackEmail.setOnClickListener {
                val mailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${fbCfg.supportEmail}")).apply {
                    putExtra(Intent.EXTRA_SUBJECT, "Tafer Beta v${BuildConfig.VERSION_NAME} (${config.testerAlias})")
                }
                runCatching { startActivity(mailIntent) }
            }
        } else {
            btnFeedbackEmail.visibility = View.GONE
        }

        val driverLabel = config.driverFirstName.ifBlank { "You" }
        val thread = feedbackStore.buildMergedThread(matchingReplies, lang, driverLabel)
        FeedbackThreadRenderer.render(this, llFeedbackThread, thread, lang)
    }

    private fun refreshDashboardUi(force: Boolean = false) {
        val entries = historyStore.getAll()
        val lang = config.appLanguage
        val cur = config.currencySymbol
        val sig = "$lang|$cur|$activeFeedFilter|$feedExpandedLimit|${entries.size}|${entries.joinToString(",") { "${it.id}:${it.accepted}:${it.verdict}:${it.bannerShown}:${it.filterNote.hashCode()}" }}"
        if (!force && sig == lastDashboardSignature) return
        lastDashboardSignature = sig

        val stats = RideHistoryStore.computeStats(entries, RideHistoryStore.startOfTodayMs())
        tvKpiNetToday.text = "$cur${stats.totalNet.roundToInt()}"
        val avgRounded = (stats.avgNetPerKm * 10.0).roundToInt() / 10.0
        tvKpiAvgNetKm.text = "$cur$avgRounded/km"
        val kmRounded = (stats.totalKm * 10.0).roundToInt() / 10.0
        tvKpiAcceptedRides.text = "${stats.acceptedCount} rides ($kmRounded km)"
        tvKpiOffersSeen.text = "${stats.seenCount} checked, ${stats.shownCount} shown"

        val costs = (stats.totalGross - stats.totalNet).coerceAtLeast(0.0)
        val allStats = RideHistoryStore.computeStats(entries, 0L)
        tvRevenueBreakdown.text = buildString {
            append("Gross $cur${stats.totalGross.roundToInt()}, costs -$cur${costs.roundToInt()}")
            if (allStats.totalNet > stats.totalNet + 0.5) {
                append(" (all-time $cur${allStats.totalNet.roundToInt()})")
            }
        }

        if (stats.byPlatform.isEmpty()) {
            tvPlatformBreakdown.visibility = View.GONE
        } else {
            tvPlatformBreakdown.visibility = View.VISIBLE
            tvPlatformBreakdown.text = stats.byPlatform.entries.joinToString(", ") { (plat, pair) ->
                "$plat ${pair.first} ($cur${pair.second.roundToInt()})"
            }
        }

        val filteredEntries = when (activeFeedFilter) {
            "ACCEPT" -> entries.filter { it.verdict == "ACCEPT" }
            "MAYBE" -> entries.filter { it.verdict == "MAYBE" }
            "DECLINE" -> entries.filter { it.verdict == "DECLINE" }
            "LOGGED" -> entries.filter { it.accepted }
            else -> entries
        }

        DashboardFeedRenderer.render(
            context = this,
            container = llRideHistoryList,
            allEntriesEmpty = entries.isEmpty(),
            filteredEntries = filteredEntries,
            lang = lang,
            historyStore = historyStore,
            expandedLimit = feedExpandedLimit,
            onShowMore = {
                feedExpandedLimit += 15
                refreshDashboardUi(force = true)
            },
            onRefresh = { refreshDashboardUi(force = true) }
        )
    }

    private fun refreshBillingUi() {
        val billingCfg = RemoteConfigManager.getActiveConfig(applicationContext).billing
        val bCur = billingCfg.currencySymbol.ifBlank { config.currencySymbol }
        val status = BillingManager.getAccessStatus(config, billingCfg)
        tvSubscriptionStatus.text = status.label

        val qFinal = BillingManager.discountedPrice(billingCfg.quarterlyPriceInr, config.discountPercent)
        val yFinal = BillingManager.discountedPrice(billingCfg.yearlyPriceInr, config.discountPercent)
        val qPerMo = (qFinal / 3.0).roundToInt()
        val yPerMo = (yFinal / 12.0).roundToInt()
        btnPlanMonthly.text = if (selectedPlanYearly) "3 Months $bCur$qFinal\n(~$bCur$qPerMo/mo)" else "✓ 3 Months $bCur$qFinal\n(~$bCur$qPerMo/mo)"
        btnPlanYearly.text = if (selectedPlanYearly) "✓ Yearly $bCur$yFinal\n(~$bCur$yPerMo/mo)" else "Yearly $bCur$yFinal\n(~$bCur$yPerMo/mo)"

        val basePrice = if (selectedPlanYearly) billingCfg.yearlyPriceInr else billingCfg.quarterlyPriceInr
        val finalPrice = if (selectedPlanYearly) yFinal else qFinal
        val period = if (selectedPlanYearly) "year" else "3 months"
        tvPlanSummary.text = if (config.discountPercent in 1..99 && config.appliedPromoCode.isNotBlank()) {
            "Selected: $bCur$finalPrice/$period (was $bCur$basePrice · ${config.discountPercent}% off with ${config.appliedPromoCode})"
        } else {
            "Selected: $bCur$finalPrice/$period · Pay with UPI or Card via ${billingCfg.checkoutProvider}"
        }
        btnPayNow.text = if (finalPrice <= 0) "Free Pro Active ✓" else "Pay $bCur$finalPrice (UPI / Card)"

        val hasCheckout = billingCfg.paymentLinkQuarterly.isNotBlank() || billingCfg.paymentLinkYearly.isNotBlank()
        val promoList = billingCfg.promoCodes.values.take(2)
        if (!hasCheckout && promoList.isNotEmpty()) {
            tvBetaPromoHint.visibility = View.VISIBLE
            tvBetaPromoHint.text = "Beta offer: " + promoList.joinToString(" or ") { p ->
                val desc = p.label.ifBlank {
                    if (p.type == "free_days") "${p.days} days free" else "${p.percent}% off"
                }
                "${p.code} ($desc)"
            }
            etPromoCode.hint = "Promo code (${promoList.first().code})"
        } else {
            tvBetaPromoHint.visibility = View.GONE
        }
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
                btn.setTextColor(ContextCompat.getColor(this, R.color.on_primary))
            } else {
                btn.setBackgroundColor(Color.TRANSPARENT)
                btn.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            }
        }
        tvAlertFilterDesc.text = AppStrings.alertFilterDesc(config.appLanguage, mode)
    }

    private fun updateOverlayPositionUi() {
        val mode = config.overlayPositionMode.uppercase()
        val items = listOf(
            btnPosAuto to "AUTO",
            btnPosTop to "TOP",
            btnPosBottom to "BOTTOM"
        )
        for ((btn, key) in items) {
            if (key == mode) {
                btn.setBackgroundResource(R.drawable.bg_pill_active)
                btn.setTextColor(ContextCompat.getColor(this, R.color.on_primary))
            } else {
                btn.setBackgroundColor(Color.TRANSPARENT)
                btn.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            }
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val am = getSystemService(ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val enabled = runCatching {
            am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)
        }.getOrDefault(emptyList())
        return enabled.any { it.resolveInfo?.serviceInfo?.packageName == packageName }
    }

    companion object {
        const val EXTRA_OPEN_TAB = "extra_open_tab"
    }
}
