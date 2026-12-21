package com.ridecopilot

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class OnboardingActivity : AppCompatActivity() {

    private lateinit var config: ConfigStore
    private lateinit var progressSteps: ProgressBar
    private lateinit var tvStepCounter: TextView
    private lateinit var tvOnboardTitle: TextView
    private lateinit var tvOnboardSubtitle: TextView

    private lateinit var cardOnbAnnouncement: LinearLayout
    private lateinit var tvOnbAnnouncementTitle: TextView
    private lateinit var tvOnbAnnouncementBody: TextView
    private lateinit var btnOnbAnnouncementCta: Button
    private lateinit var btnOnbDismissAnnouncement: Button

    private lateinit var step1Container: LinearLayout
    private lateinit var step2Container: LinearLayout
    private lateinit var step3RulesContainer: LinearLayout
    private lateinit var step4PermissionsContainer: LinearLayout
    private lateinit var step5GuideContainer: LinearLayout

    private lateinit var etPhone: EditText
    private lateinit var etFirstName: EditText
    private lateinit var tvOnboardError: TextView

    private lateinit var btnCatBike: Button
    private lateinit var btnCatCar: Button
    private lateinit var btnCatAuto: Button
    private lateinit var btnFuelPetrol: Button
    private lateinit var btnFuelCng: Button
    private lateinit var btnFuelElectric: Button
    private lateinit var btnFuelDiesel: Button
    private lateinit var spinnerModel: Spinner
    private lateinit var etCustomModel: EditText
    private lateinit var tvPresetPreviewTitle: TextView
    private lateinit var tvPresetFuelVal: TextView
    private lateinit var tvFuelCalcFormula: TextView
    private lateinit var tvPresetMileageLabel: TextView
    private lateinit var tvPresetFuelPriceLabel: TextView
    private lateinit var etOnbMileage: EditText
    private lateinit var etOnbFuelPrice: EditText
    private lateinit var btnOwnVehicle: Button
    private lateinit var btnRentVehicle: Button
    private lateinit var layoutOwnedCost: LinearLayout
    private lateinit var layoutRentedCost: LinearLayout
    private lateinit var tvPurchasePriceLabel: TextView
    private lateinit var etOnbPurchasePrice: EditText
    private lateinit var btnRentWeekly: Button
    private lateinit var btnRentMonthly: Button
    private lateinit var tvRentalCostLabel: TextView
    private lateinit var etOnbRentalCost: EditText
    private lateinit var tvRentalDailySummary: TextView
    private lateinit var tvPresetNetKmVal: TextView
    private lateinit var tvPresetNetHrVal: TextView
    private lateinit var tvPresetDetourVal: TextView
    private lateinit var tvPresetMaxTripVal: TextView
    private lateinit var tvRulesFooterNote: TextView

    private lateinit var tvPermProgressSummary: TextView
    private lateinit var tvPermNotifBadge: TextView
    private lateinit var tvPermA11yBadge: TextView
    private lateinit var tvPermOverlayBadge: TextView
    private lateinit var btnPermNotif: Button
    private lateinit var btnPermA11y: Button
    private lateinit var btnPermOverlay: Button
    private lateinit var cardRestrictedSettingsTip: LinearLayout
    private lateinit var tvRestrictedSettingsTip: TextView
    private lateinit var btnPermAppInfo: Button

    private lateinit var btnBack: Button
    private lateinit var btnNext: Button

    private var currentStep = 1
    private var selectedCategory: VehicleCategory = VehicleCategory.BIKE_SCOOTER
    private var selectedFuel: FuelType = FuelType.PETROL
    private var currentModels: List<VehicleModelPreset> = emptyList()
    private var selectedPreset: VehicleModelPreset = VehicleCatalog.allModels.first()
    private var selectedOwnership: String = "OWNED"
    private var selectedRentalPeriod: String = "WEEKLY"
    private var isUpdatingCostFields = false
    private var isEditMode = false
    private var onboardingStartMs: Long = 0L
    private var lastPermNotif = false
    private var lastPermA11y = false
    private var lastPermOverlay = false
    private var permsInitialized = false

    private val remoteConfigListener: (ParserConfig) -> Unit = { cfg ->
        if (!isFinishing && !isDestroyed) {
            runOnUiThread { bindAnnouncements(cfg) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)

        config = ConfigStore(applicationContext)
        isEditMode = intent.getBooleanExtra(EXTRA_EDIT_MODE, false)
        currentStep = intent.getIntExtra(EXTRA_START_STEP, 1).coerceIn(1, 5)
        onboardingStartMs = System.currentTimeMillis()
        RemoteLogUploader.sendOnboardingEvent(
            applicationContext,
            eventType = "OnboardingOpened",
            step = currentStep,
            details = mapOf("is_edit_mode" to isEditMode)
        )

        progressSteps = findViewById(R.id.progressOnboardSteps)
        tvStepCounter = findViewById(R.id.tvOnboardStepCounter)
        tvOnboardTitle = findViewById(R.id.tvOnboardTitle)
        tvOnboardSubtitle = findViewById(R.id.tvOnboardSubtitle)

        cardOnbAnnouncement = findViewById(R.id.cardOnbAnnouncement)
        tvOnbAnnouncementTitle = findViewById(R.id.tvOnbAnnouncementTitle)
        tvOnbAnnouncementBody = findViewById(R.id.tvOnbAnnouncementBody)
        btnOnbAnnouncementCta = findViewById(R.id.btnOnbAnnouncementCta)
        btnOnbDismissAnnouncement = findViewById(R.id.btnOnbDismissAnnouncement)

        step1Container = findViewById(R.id.step1Account)
        step2Container = findViewById(R.id.step2Vehicle)
        step3RulesContainer = findViewById(R.id.step3Rules)
        step4PermissionsContainer = findViewById(R.id.step4Permissions)
        step5GuideContainer = findViewById(R.id.step5Guide)

        etPhone = findViewById(R.id.etOnboardPhone)
        etFirstName = findViewById(R.id.etOnboardFirstName)
        tvOnboardError = findViewById(R.id.tvOnboardError)

        btnCatBike = findViewById(R.id.btnCatBike)
        btnCatCar = findViewById(R.id.btnCatCar)
        btnCatAuto = findViewById(R.id.btnCatAuto)
        btnFuelPetrol = findViewById(R.id.btnFuelPetrol)
        btnFuelCng = findViewById(R.id.btnFuelCng)
        btnFuelElectric = findViewById(R.id.btnFuelElectric)
        btnFuelDiesel = findViewById(R.id.btnFuelDiesel)
        spinnerModel = findViewById(R.id.spinnerVehicleModel)
        etCustomModel = findViewById(R.id.etCustomVehicleModel)
        tvPresetPreviewTitle = findViewById(R.id.tvPresetPreviewTitle)
        tvPresetFuelVal = findViewById(R.id.tvPresetFuelVal)
        tvFuelCalcFormula = findViewById(R.id.tvFuelCalcFormula)
        tvPresetMileageLabel = findViewById(R.id.tvPresetMileageLabel)
        tvPresetFuelPriceLabel = findViewById(R.id.tvPresetFuelPriceLabel)
        etOnbMileage = findViewById(R.id.etOnbMileage)
        etOnbFuelPrice = findViewById(R.id.etOnbFuelPrice)
        btnOwnVehicle = findViewById(R.id.btnOwnVehicle)
        btnRentVehicle = findViewById(R.id.btnRentVehicle)
        layoutOwnedCost = findViewById(R.id.layoutOwnedCost)
        layoutRentedCost = findViewById(R.id.layoutRentedCost)
        tvPurchasePriceLabel = findViewById(R.id.tvPurchasePriceLabel)
        etOnbPurchasePrice = findViewById(R.id.etOnbPurchasePrice)
        btnRentWeekly = findViewById(R.id.btnRentWeekly)
        btnRentMonthly = findViewById(R.id.btnRentMonthly)
        tvRentalCostLabel = findViewById(R.id.tvRentalCostLabel)
        etOnbRentalCost = findViewById(R.id.etOnbRentalCost)
        tvRentalDailySummary = findViewById(R.id.tvRentalDailySummary)
        tvPresetNetKmVal = findViewById(R.id.tvPresetNetKmVal)
        tvPresetNetHrVal = findViewById(R.id.tvPresetNetHrVal)
        tvPresetDetourVal = findViewById(R.id.tvPresetDetourVal)
        tvPresetMaxTripVal = findViewById(R.id.tvPresetMaxTripVal)
        tvRulesFooterNote = findViewById(R.id.tvRulesFooterNote)

        tvPermProgressSummary = findViewById(R.id.tvPermProgressSummary)
        tvPermNotifBadge = findViewById(R.id.tvPermNotifBadge)
        tvPermA11yBadge = findViewById(R.id.tvPermA11yBadge)
        tvPermOverlayBadge = findViewById(R.id.tvPermOverlayBadge)
        btnPermNotif = findViewById(R.id.btnPermNotif)
        btnPermA11y = findViewById(R.id.btnPermA11y)
        btnPermOverlay = findViewById(R.id.btnPermOverlay)
        cardRestrictedSettingsTip = findViewById(R.id.cardRestrictedSettingsTip)
        tvRestrictedSettingsTip = findViewById(R.id.tvRestrictedSettingsTip)
        btnPermAppInfo = findViewById(R.id.btnPermAppInfo)

        btnBack = findViewById(R.id.btnOnboardBack)
        btnNext = findViewById(R.id.btnFinishOnboarding)

        val defaultPrefix = when (Locale.getDefault().country.uppercase()) {
            "IN" -> "+91 "
            "SG" -> "+65 "
            "MY" -> "+60 "
            "TH" -> "+66 "
            else -> "+91 "
        }
        etPhone.setText(config.driverPhone.ifBlank { defaultPrefix })
        etFirstName.setText(config.driverFirstName)

        selectedCategory = VehicleCategory.fromName(config.vehicleCategory)
        val validFuels = VehicleCatalog.fuelOptionsFor(selectedCategory)
        val savedFuel = FuelType.fromName(config.vehicleFuelType)
        selectedFuel = if (savedFuel in validFuels) savedFuel else validFuels.first()
        selectedOwnership = config.vehicleOwnership.takeIf { it == "OWNED" || it == "RENTED" } ?: "OWNED"
        selectedRentalPeriod = config.vehicleRentalPeriod.takeIf { it == "WEEKLY" || it == "MONTHLY" } ?: "WEEKLY"

        btnCatBike.setOnClickListener { selectCategory(VehicleCategory.BIKE_SCOOTER) }
        btnCatCar.setOnClickListener { selectCategory(VehicleCategory.CAR) }
        btnCatAuto.setOnClickListener { selectCategory(VehicleCategory.AUTO) }

        btnFuelPetrol.setOnClickListener { selectFuel(FuelType.PETROL) }
        btnFuelCng.setOnClickListener { selectFuel(FuelType.CNG) }
        btnFuelElectric.setOnClickListener { selectFuel(FuelType.ELECTRIC) }
        btnFuelDiesel.setOnClickListener { selectFuel(FuelType.DIESEL) }

        btnOwnVehicle.setOnClickListener {
            selectedOwnership = "OWNED"
            refreshOwnershipUi(resetDefaultCost = false)
        }
        btnRentVehicle.setOnClickListener {
            selectedOwnership = "RENTED"
            refreshOwnershipUi(resetDefaultCost = etOnbRentalCost.text.isNullOrBlank())
        }
        btnRentWeekly.setOnClickListener {
            if (selectedRentalPeriod != "WEEKLY") {
                selectedRentalPeriod = "WEEKLY"
                refreshOwnershipUi(resetDefaultCost = true)
            }
        }
        btnRentMonthly.setOnClickListener {
            if (selectedRentalPeriod != "MONTHLY") {
                selectedRentalPeriod = "MONTHLY"
                refreshOwnershipUi(resetDefaultCost = true)
            }
        }

        val liveCalcWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (!isUpdatingCostFields) {
                    updateLiveFuelCalculation()
                    updateRentalDailySummary()
                }
            }
        }
        etOnbMileage.addTextChangedListener(liveCalcWatcher)
        etOnbFuelPrice.addTextChangedListener(liveCalcWatcher)
        etOnbRentalCost.addTextChangedListener(liveCalcWatcher)

        spinnerModel.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position in currentModels.indices) {
                    val prevId = selectedPreset.id
                    selectedPreset = currentModels[position]
                    etCustomModel.visibility = if (selectedPreset.isCustom) View.VISIBLE else View.GONE
                    val modelChanged = prevId != selectedPreset.id
                    populateVehicleCostFields(preserveSaved = !modelChanged && config.vehicleModelId == selectedPreset.id)
                    updatePreview()
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnPermNotif.setOnClickListener {
            RemoteLogUploader.sendOnboardingEvent(applicationContext, "PermissionClicked", currentStep, mapOf("permission" to "notification_listener"))
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        btnPermA11y.setOnClickListener {
            RemoteLogUploader.sendOnboardingEvent(applicationContext, "PermissionClicked", currentStep, mapOf("permission" to "accessibility"))
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        btnPermOverlay.setOnClickListener {
            RemoteLogUploader.sendOnboardingEvent(applicationContext, "PermissionClicked", currentStep, mapOf("permission" to "overlay"))
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
        btnPermAppInfo.setOnClickListener {
            RemoteLogUploader.sendOnboardingEvent(applicationContext, "PermissionClicked", currentStep, mapOf("permission" to "app_info_restricted_settings"))
            runCatching {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        }

        findViewById<Button>(R.id.btnGuideSoundGreen).setOnClickListener {
            OfferSoundPlayer.playGreen(this)
        }
        findViewById<Button>(R.id.btnGuideSoundOrange).setOnClickListener {
            OfferSoundPlayer.playOrange(this)
        }
        findViewById<Button>(R.id.btnGuideSoundRed).setOnClickListener {
            OfferSoundPlayer.playRed(this)
        }

        findViewById<Button>(R.id.btnTryDemoBanner).setOnClickListener {
            RemoteLogUploader.sendOnboardingEvent(
                applicationContext,
                "DemoBannerTried",
                currentStep,
                mapOf("overlay_ok" to Settings.canDrawOverlays(this), "vehicle_id" to selectedPreset.id)
            )
            val activeCfg = RemoteConfigManager.getActiveConfig(applicationContext)
            val tuning = activeCfg.tuning
            val pickupKm = min(0.3, config.maxDetourKm * 0.4).coerceAtLeast(0.1)
            val tripKm = min(5.4, selectedPreset.maxTripKm * 0.4).coerceAtLeast(2.0)
            val durationMin = 15
            val totalKm = pickupKm + tripKm
            val commFactor = (1.0 - selectedPreset.commissionPercent / 100.0).coerceAtLeast(0.25)
            val liveFuelPerKm = currentComputedFuelCostPerKm()
            val targetNet = max(totalKm * selectedPreset.minNetPerKm * 1.28, selectedPreset.minNetPerHour * (durationMin / 60.0) * 1.25)
            val demoFare = ((targetNet + totalKm * liveFuelPerKm) / commFactor).roundToInt().toDouble()

            val demoOffer = ParsedRideOffer(
                platform = "Uber",
                fareAmount = demoFare,
                currencySymbol = config.currencySymbol,
                pickupKm = pickupKm,
                tripKm = tripKm,
                pickupLocation = "Civil Lines",
                dropLocation = "Ashok Nagar",
                durationMin = durationMin
            )
            val targetPt = LatLngPoint(26.9050, 75.7870)
            val pickupPt = LatLngPoint(targetPt.lat + (pickupKm / 111.0), targetPt.lng)
            val settings = CopilotSettings(
                currencySymbol = config.currencySymbol,
                fuelCostPerKm = liveFuelPerKm,
                commissionPercent = selectedPreset.commissionPercent,
                minNetPerKm = selectedPreset.minNetPerKm,
                maxDetourKm = config.maxDetourKm,
                targetDestination = "Civil Lines",
                targetPoint = targetPt,
                minNetPerHour = selectedPreset.minNetPerHour,
                maxPickupKm = selectedPreset.maxPickupKm,
                maxTripKm = selectedPreset.maxTripKm,
                maxDurationMin = config.maxDurationMin,
                maybePayRatio = tuning.maybePayRatio,
                maybeHourlyRatio = tuning.maybeHourlyRatio,
                maybeDetourMultiplier = tuning.maybeDetourMultiplier,
                appLanguage = config.appLanguage
            )
            val eval = RouteAndProfitCalculator.evaluate(
                demoOffer, settings, LatLngPoint(26.9040, 75.7860), pickupPt
            )
            if (config.soundChimesEnabled) {
                OfferSoundPlayer.playForVerdict(this, eval.verdict)
            }
            if (Settings.canDrawOverlays(this)) {
                OfferOverlayService.show(
                    context = this,
                    eval = eval,
                    speak = config.voiceAlertsEnabled,
                    currencySymbol = config.currencySymbol
                )
            } else {
                showInAppBannerPreview(eval)
            }
        }

        val spinnerOnbLang = findViewById<Spinner>(R.id.spinnerOnbLanguage)
        val langLabels = AppStrings.SUPPORTED_LANGUAGES.map { it.label }
        val langAdapter = ArrayAdapter(this, R.layout.item_spinner_cockpit, langLabels)
        langAdapter.setDropDownViewResource(R.layout.item_spinner_dropdown_cockpit)
        spinnerOnbLang.adapter = langAdapter
        spinnerOnbLang.setSelection(AppStrings.indexOfLang(config.appLanguage), false)
        spinnerOnbLang.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val chosen = AppStrings.SUPPORTED_LANGUAGES.getOrNull(pos)?.code ?: "en"
                if (chosen != config.appLanguage) {
                    config.appLanguage = chosen
                    renderStep()
                    bindAnnouncements(RemoteConfigManager.getActiveConfig(applicationContext))
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnBack.setOnClickListener {
            tvOnboardError.visibility = View.GONE
            if (currentStep > 1) {
                currentStep -= 1
                renderStep()
            } else if (isEditMode) {
                finish()
            }
        }

        btnNext.setOnClickListener { handleNextClick() }

        RemoteConfigManager.addListener(remoteConfigListener)
        refreshCategoryAndFuelUi(preserveSavedModel = true)
        renderStep()
    }

    override fun onDestroy() {
        RemoteConfigManager.removeListener(remoteConfigListener)
        super.onDestroy()
    }

    private fun bindAnnouncements(cfg: ParserConfig) {
        AnnouncementNotifier.bindInAppUi(
            activity = this,
            parserConfig = cfg,
            bannerCard = cardOnbAnnouncement,
            titleTv = tvOnbAnnouncementTitle,
            bodyTv = tvOnbAnnouncementBody,
            ctaBtn = btnOnbAnnouncementCta,
            dismissBtn = btnOnbDismissAnnouncement,
            allowModal = true
        )
    }

    private fun showInAppBannerPreview(eval: OfferEvaluation) {
        BannerPreviewDialog.show(
            activity = this,
            eval = eval,
            currencySymbol = config.currencySymbol,
            noteText = "Preview mode — enable 'Floating Banner Over Apps' in Step 4 to show this live over Google Maps.",
            onLogClick = {
                Toast.makeText(this, "Preview only — tap Log ✓ on live rides!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionCards()
        val cfg = RemoteConfigManager.getActiveConfig(applicationContext, foreground = true)
        bindAnnouncements(cfg)
    }

    private fun handleNextClick() {
        tvOnboardError.visibility = View.GONE
        when (currentStep) {
            1 -> {
                val phone = etPhone.text.toString().trim()
                val digitsOnly = phone.filter { it.isDigit() }
                val firstName = etFirstName.text.toString().trim()
                if (digitsOnly.length < 9) {
                    tvOnboardError.text = "Please enter a valid mobile number."
                    tvOnboardError.visibility = View.VISIBLE
                    return
                }
                if (firstName.length < 2) {
                    tvOnboardError.text = "Please enter your first name (at least 2 letters)."
                    tvOnboardError.visibility = View.VISIBLE
                    return
                }
                config.driverPhone = phone
                config.driverFirstName = firstName
                val cleanNameAlias = firstName.lowercase().replace(Regex("[^a-z0-9_]"), "_").trim('_')
                if (cleanNameAlias.isNotEmpty() && config.testerAlias.startsWith("driver_")) {
                    config.testerAlias = cleanNameAlias
                }
                RemoteLogUploader.sendOnboardingEvent(applicationContext, "StepCompleted", 1)
                currentStep = 2
                renderStep()
            }
            2 -> {
                val editedMileage = etOnbMileage.text.toString().trim().toDoubleOrNull()
                val editedFuelPrice = etOnbFuelPrice.text.toString().trim().toDoubleOrNull()
                val editedRentalCost = etOnbRentalCost.text.toString().trim().toDoubleOrNull()
                val editedPurchasePrice = etOnbPurchasePrice.text.toString().trim().toDoubleOrNull()
                VehicleCatalog.applyPresetToConfig(
                    preset = selectedPreset,
                    config = config,
                    customModelName = etCustomModel.text.toString(),
                    mileageOverride = editedMileage,
                    fuelPriceOverride = editedFuelPrice,
                    ownership = selectedOwnership,
                    rentalPeriod = selectedRentalPeriod,
                    rentalCost = editedRentalCost,
                    purchasePrice = editedPurchasePrice
                )
                RemoteLogUploader.sendDriverProfileEvent(
                    applicationContext,
                    if (isEditMode) "ProfileUpdated" else "DriverSignup"
                )
                RemoteLogUploader.sendOnboardingEvent(
                    applicationContext,
                    "StepCompleted",
                    2,
                    mapOf("vehicle_model" to config.vehicleModelName, "is_edit_mode" to isEditMode)
                )
                if (isEditMode) {
                    Toast.makeText(this, "${config.vehicleModelName} stats applied!", Toast.LENGTH_SHORT).show()
                    finish()
                    return
                }
                currentStep = 3
                renderStep()
            }
            3 -> {
                RemoteLogUploader.sendOnboardingEvent(applicationContext, "StepCompleted", 3)
                currentStep = 4
                renderStep()
            }
            4 -> {
                val notifOk = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
                val a11yOk = isAccessibilityEnabled()
                val overlayOk = Settings.canDrawOverlays(this)
                RemoteLogUploader.sendOnboardingEvent(
                    applicationContext,
                    "StepCompleted",
                    4,
                    mapOf(
                        "perm_notif" to notifOk,
                        "perm_a11y" to a11yOk,
                        "perm_overlay" to overlayOk,
                        "granted_count" to listOf(notifOk, a11yOk, overlayOk).count { it }
                    )
                )
                if (isEditMode) {
                    finish()
                    return
                }
                currentStep = 5
                renderStep()
            }
            5 -> {
                config.onboardingCompleted = true
                val elapsedSec = ((System.currentTimeMillis() - onboardingStartMs) / 1000L).coerceAtLeast(0L)
                RemoteLogUploader.sendOnboardingEvent(
                    applicationContext,
                    "OnboardingCompleted",
                    5,
                    mapOf("duration_sec" to elapsedSec)
                )
                Toast.makeText(
                    this,
                    "You're all set, ${config.driverFirstName}! Open Uber or Rapido to start.",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }
        }
    }

    private fun renderStep() {
        val totalSteps = if (isEditMode && currentStep <= 2) 2 else 5
        progressSteps.max = totalSteps
        progressSteps.progress = currentStep.coerceAtMost(totalSteps)
        tvStepCounter.text = "Step $currentStep of $totalSteps"

        step1Container.visibility = if (currentStep == 1) View.VISIBLE else View.GONE
        step2Container.visibility = if (currentStep == 2) View.VISIBLE else View.GONE
        step3RulesContainer.visibility = if (currentStep == 3) View.VISIBLE else View.GONE
        step4PermissionsContainer.visibility = if (currentStep == 4) View.VISIBLE else View.GONE
        step5GuideContainer.visibility = if (currentStep == 5) View.VISIBLE else View.GONE

        btnBack.visibility = if (currentStep > 1 || isEditMode) View.VISIBLE else View.GONE
        val lang = config.appLanguage
        btnBack.text = AppStrings.onbBackBtn(lang, currentStep == 1 && isEditMode)
        tvOnboardTitle.text = AppStrings.onbTitle(lang, currentStep)
        tvOnboardSubtitle.text = AppStrings.onbSubtitle(lang, currentStep)
        btnNext.text = AppStrings.onbNextBtn(lang, currentStep, isEditMode)
        if (currentStep == 4) refreshPermissionCards()
    }

    private fun refreshPermissionCards() {
        val notifOk = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        val a11yOk = isAccessibilityEnabled()
        val overlayOk = Settings.canDrawOverlays(this)
        if (permsInitialized) {
            if (notifOk != lastPermNotif) {
                RemoteLogUploader.sendOnboardingEvent(applicationContext, "PermissionChanged", currentStep, mapOf("permission" to "notification_listener", "granted" to notifOk))
            }
            if (a11yOk != lastPermA11y) {
                RemoteLogUploader.sendOnboardingEvent(applicationContext, "PermissionChanged", currentStep, mapOf("permission" to "accessibility", "granted" to a11yOk))
            }
            if (overlayOk != lastPermOverlay) {
                RemoteLogUploader.sendOnboardingEvent(applicationContext, "PermissionChanged", currentStep, mapOf("permission" to "overlay", "granted" to overlayOk))
            }
        }
        lastPermNotif = notifOk
        lastPermA11y = a11yOk
        lastPermOverlay = overlayOk
        permsInitialized = true
        val count = listOf(notifOk, a11yOk, overlayOk).count { it }

        tvPermProgressSummary.text = if (count == 3) {
            "✓ All 3 permissions enabled — ready!"
        } else {
            "$count / 3 enabled · 100% read-only"
        }

        updateBadge(tvPermNotifBadge, btnPermNotif, notifOk)
        updateBadge(tvPermA11yBadge, btnPermA11y, a11yOk)
        updateBadge(tvPermOverlayBadge, btnPermOverlay, overlayOk)

        val showRestrictedHelp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (!notifOk || !a11yOk)
        cardRestrictedSettingsTip.visibility = if (showRestrictedHelp) View.VISIBLE else View.GONE
        if (showRestrictedHelp) {
            val lang = config.appLanguage
            tvRestrictedSettingsTip.text = AppStrings.restrictedSettingsTip(lang)
            btnPermAppInfo.text = AppStrings.btnOpenAppInfo(lang)
        }
    }

    private fun updateBadge(badge: TextView, button: Button, enabled: Boolean) {
        if (enabled) {
            badge.text = "✓ ENABLED"
            badge.setBackgroundResource(R.drawable.bg_badge_green)
            badge.setTextColor(ContextCompat.getColor(this, R.color.verdict_green_text))
            button.text = "Enabled ✓"
            button.alpha = 0.65f
        } else {
            badge.text = "REQUIRED"
            badge.setBackgroundResource(R.drawable.bg_badge_red)
            badge.setTextColor(ContextCompat.getColor(this, R.color.verdict_red_text))
            button.text = "Enable Now"
            button.alpha = 1.0f
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val enabledServices = runCatching {
            am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)
        }.getOrDefault(emptyList())
        return enabledServices.any { it.resolveInfo?.serviceInfo?.packageName == packageName }
    }

    private fun selectCategory(category: VehicleCategory) {
        selectedCategory = category
        val allowed = VehicleCatalog.fuelOptionsFor(category)
        if (selectedFuel !in allowed) selectedFuel = allowed.first()
        refreshCategoryAndFuelUi(preserveSavedModel = false)
    }

    private fun selectFuel(fuel: FuelType) {
        selectedFuel = fuel
        refreshCategoryAndFuelUi(preserveSavedModel = false)
    }

    private fun styleChip(btn: Button, selected: Boolean) {
        if (selected) {
            btn.setBackgroundResource(R.drawable.bg_chip_selected)
            btn.setTextColor(ContextCompat.getColor(this, R.color.on_primary))
        } else {
            btn.setBackgroundResource(R.drawable.bg_chip_unselected)
            btn.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        }
    }

    private fun refreshCategoryAndFuelUi(preserveSavedModel: Boolean) {
        styleChip(btnCatBike, selectedCategory == VehicleCategory.BIKE_SCOOTER)
        styleChip(btnCatCar, selectedCategory == VehicleCategory.CAR)
        styleChip(btnCatAuto, selectedCategory == VehicleCategory.AUTO)

        val allowed = VehicleCatalog.fuelOptionsFor(selectedCategory)
        btnFuelPetrol.visibility = if (FuelType.PETROL in allowed) View.VISIBLE else View.GONE
        btnFuelCng.visibility = if (FuelType.CNG in allowed) View.VISIBLE else View.GONE
        btnFuelElectric.visibility = if (FuelType.ELECTRIC in allowed) View.VISIBLE else View.GONE
        btnFuelDiesel.visibility = if (FuelType.DIESEL in allowed) View.VISIBLE else View.GONE

        styleChip(btnFuelPetrol, selectedFuel == FuelType.PETROL)
        styleChip(btnFuelCng, selectedFuel == FuelType.CNG)
        styleChip(btnFuelElectric, selectedFuel == FuelType.ELECTRIC)
        styleChip(btnFuelDiesel, selectedFuel == FuelType.DIESEL)

        currentModels = VehicleCatalog.modelsFor(selectedCategory, selectedFuel)
        val labels = currentModels.map { it.displayLabel() }
        val adapter = ArrayAdapter(this, R.layout.item_spinner_cockpit, labels)
        adapter.setDropDownViewResource(R.layout.item_spinner_dropdown_cockpit)
        spinnerModel.adapter = adapter

        val targetIndex = if (preserveSavedModel && config.vehicleModelId.isNotBlank()) {
            currentModels.indexOfFirst { it.id == config.vehicleModelId }.takeIf { it >= 0 } ?: 0
        } else {
            0
        }
        spinnerModel.setSelection(targetIndex)
        selectedPreset = currentModels[targetIndex]
        etCustomModel.visibility = if (selectedPreset.isCustom) View.VISIBLE else View.GONE
        if (selectedPreset.isCustom && preserveSavedModel) {
            etCustomModel.setText(config.vehicleModelName)
        }
        populateVehicleCostFields(preserveSaved = preserveSavedModel && config.vehicleModelId == selectedPreset.id)
        refreshOwnershipUi(resetDefaultCost = !preserveSavedModel || config.vehicleRentalCost <= 0.0)
        updatePreview()
    }

    private fun formatCleanNumber(v: Double): String {
        return if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.1f", v)
    }

    private fun populateVehicleCostFields(preserveSaved: Boolean) {
        isUpdatingCostFields = true
        val p = selectedPreset
        val cur = config.currencySymbol
        val mileageVal = if (preserveSaved && config.vehicleMileage > 0.0) config.vehicleMileage else p.defaultMileage
        val fuelPriceVal = if (preserveSaved && config.fuelUnitPrice > 0.0) config.fuelUnitPrice else p.defaultFuelPrice
        val purchaseVal = if (preserveSaved && config.vehiclePurchasePrice > 0.0) config.vehiclePurchasePrice else p.defaultPurchasePrice

        tvPresetMileageLabel.text = when (p.fuelType) {
            FuelType.CNG -> "Mileage (km/kg)"
            FuelType.ELECTRIC -> "Range (km/charge)"
            else -> "Mileage (km/L)"
        }
        tvPresetFuelPriceLabel.text = when (p.fuelType) {
            FuelType.CNG -> "CNG price ($cur/kg)"
            FuelType.DIESEL -> "Diesel price ($cur/L)"
            FuelType.ELECTRIC -> "Full charge ($cur)"
            FuelType.PETROL -> "Petrol price ($cur/L)"
        }
        tvPurchasePriceLabel.text = "Vehicle purchase price ($cur)"

        etOnbMileage.setText(formatCleanNumber(mileageVal))
        etOnbFuelPrice.setText(formatCleanNumber(fuelPriceVal))
        etOnbPurchasePrice.setText(purchaseVal.roundToInt().toString())
        isUpdatingCostFields = false
        updateLiveFuelCalculation()
    }

    private fun refreshOwnershipUi(resetDefaultCost: Boolean) {
        val isOwned = selectedOwnership == "OWNED"
        styleChip(btnOwnVehicle, isOwned)
        styleChip(btnRentVehicle, !isOwned)
        layoutOwnedCost.visibility = if (isOwned) View.VISIBLE else View.GONE
        layoutRentedCost.visibility = if (isOwned) View.GONE else View.VISIBLE

        val isWeekly = selectedRentalPeriod == "WEEKLY"
        styleChip(btnRentWeekly, isWeekly)
        styleChip(btnRentMonthly, !isWeekly)

        val cur = config.currencySymbol
        tvRentalCostLabel.text = if (isWeekly) "Weekly rental cost ($cur)" else "Monthly rental cost ($cur)"

        if (resetDefaultCost) {
            isUpdatingCostFields = true
            val defaultRent = if (isWeekly) {
                VehicleCatalog.defaultRentalWeekly(selectedCategory)
            } else {
                VehicleCatalog.defaultRentalMonthly(selectedCategory)
            }
            val savedRent = if (config.vehicleRentalPeriod == selectedRentalPeriod && config.vehicleRentalCost > 0.0 && config.vehicleCategory == selectedCategory.name) {
                config.vehicleRentalCost
            } else {
                defaultRent
            }
            etOnbRentalCost.setText(savedRent.roundToInt().toString())
            isUpdatingCostFields = false
        }
        updateRentalDailySummary()
    }

    private fun currentComputedFuelCostPerKm(): Double {
        val mileage = etOnbMileage.text.toString().trim().toDoubleOrNull() ?: selectedPreset.defaultMileage
        val price = etOnbFuelPrice.text.toString().trim().toDoubleOrNull() ?: selectedPreset.defaultFuelPrice
        return VehicleCatalog.computeFuelCostPerKm(mileage, price, selectedPreset.fuelCostPerKm)
    }

    private fun updateLiveFuelCalculation() {
        val cur = config.currencySymbol
        val mileage = etOnbMileage.text.toString().trim().toDoubleOrNull()
        val price = etOnbFuelPrice.text.toString().trim().toDoubleOrNull()
        val perKm = currentComputedFuelCostPerKm()
        tvPresetFuelVal.text = String.format(Locale.US, "%s%.2f / km", cur, perKm)
        if (mileage != null && mileage > 0.0 && price != null && price >= 0.0) {
            val unit = when (selectedPreset.fuelType) {
                FuelType.CNG -> "km/kg"
                FuelType.ELECTRIC -> "km/chg"
                else -> "km/L"
            }
            tvFuelCalcFormula.text = "Auto-calculated: $cur${formatCleanNumber(price)} ÷ ${formatCleanNumber(mileage)} $unit"
        } else {
            tvFuelCalcFormula.text = "Enter mileage & fuel price to auto-calculate"
        }
    }

    private fun updateRentalDailySummary() {
        val cur = config.currencySymbol
        val rent = etOnbRentalCost.text.toString().trim().toDoubleOrNull()
        if (rent != null && rent > 0.0) {
            val days = if (selectedRentalPeriod == "WEEKLY") 7.0 else 30.0
            val perDay = (rent / days).roundToInt()
            tvRentalDailySummary.text = "≈ $cur$perDay / day fixed rental cost"
        } else {
            tvRentalDailySummary.text = "Enter your rental amount to track daily fixed cost"
        }
    }

    private fun updatePreview() {
        val cur = config.currencySymbol
        val p = selectedPreset
        tvPresetPreviewTitle.text = "${p.name} (${p.fuelType.label})"
        updateLiveFuelCalculation()
        tvPresetNetKmVal.text = "≥ $cur${p.minNetPerKm}"
        tvPresetNetHrVal.text = "≥ $cur${p.minNetPerHour.toInt()}/h"
        tvPresetDetourVal.text = "≤ ${config.maxDetourKm} km\n≤ ${config.maxExtraTargetMin} min"
        tvPresetMaxTripVal.text = "≤ ${p.maxTripKm.toInt()} km"
        tvRulesFooterNote.text = "Pre-filled for ${p.name}. You can adjust every rule anytime in Settings."
    }

    companion object {
        const val EXTRA_EDIT_MODE = "extra_edit_mode"
        const val EXTRA_START_STEP = "extra_start_step"
    }
}
