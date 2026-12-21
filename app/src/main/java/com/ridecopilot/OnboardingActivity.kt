package com.ridecopilot

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.accessibility.AccessibilityManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import kotlin.math.roundToInt

class OnboardingActivity : AppCompatActivity() {

    private lateinit var config: ConfigStore
    private lateinit var progressSteps: ProgressBar
    private lateinit var tvStepCounter: TextView
    private lateinit var tvOnboardTitle: TextView
    private lateinit var tvOnboardSubtitle: TextView

    private lateinit var step1Container: LinearLayout
    private lateinit var step2Container: LinearLayout
    private lateinit var step3Container: LinearLayout
    private lateinit var step4Container: LinearLayout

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
    private lateinit var tvPresetFuelLabel: TextView
    private lateinit var tvPresetFuelVal: TextView
    private lateinit var tvPresetCommVal: TextView
    private lateinit var tvPresetNetKmVal: TextView
    private lateinit var tvPresetNetHrVal: TextView
    private lateinit var tvPresetPreview: TextView

    private lateinit var tvPermProgressSummary: TextView
    private lateinit var tvPermNotifBadge: TextView
    private lateinit var tvPermA11yBadge: TextView
    private lateinit var tvPermOverlayBadge: TextView
    private lateinit var btnPermNotif: Button
    private lateinit var btnPermA11y: Button
    private lateinit var btnPermOverlay: Button

    private lateinit var btnBack: Button
    private lateinit var btnNext: Button

    private var currentStep = 1
    private var selectedCategory: VehicleCategory = VehicleCategory.BIKE_SCOOTER
    private var selectedFuel: FuelType = FuelType.PETROL
    private var currentModels: List<VehicleModelPreset> = emptyList()
    private var selectedPreset: VehicleModelPreset = VehicleCatalog.allModels.first()
    private var isEditMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)

        config = ConfigStore(applicationContext)
        isEditMode = intent.getBooleanExtra(EXTRA_EDIT_MODE, false)
        currentStep = intent.getIntExtra(EXTRA_START_STEP, 1).coerceIn(1, 4)

        progressSteps = findViewById(R.id.progressOnboardSteps)
        tvStepCounter = findViewById(R.id.tvOnboardStepCounter)
        tvOnboardTitle = findViewById(R.id.tvOnboardTitle)
        tvOnboardSubtitle = findViewById(R.id.tvOnboardSubtitle)

        step1Container = findViewById(R.id.step1Account)
        step2Container = findViewById(R.id.step2Vehicle)
        step3Container = findViewById(R.id.step3Permissions)
        step4Container = findViewById(R.id.step4Guide)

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
        tvPresetFuelLabel = findViewById(R.id.tvPresetFuelLabel)
        tvPresetFuelVal = findViewById(R.id.tvPresetFuelVal)
        tvPresetCommVal = findViewById(R.id.tvPresetCommVal)
        tvPresetNetKmVal = findViewById(R.id.tvPresetNetKmVal)
        tvPresetNetHrVal = findViewById(R.id.tvPresetNetHrVal)
        tvPresetPreview = findViewById(R.id.tvPresetPreview)

        tvPermProgressSummary = findViewById(R.id.tvPermProgressSummary)
        tvPermNotifBadge = findViewById(R.id.tvPermNotifBadge)
        tvPermA11yBadge = findViewById(R.id.tvPermA11yBadge)
        tvPermOverlayBadge = findViewById(R.id.tvPermOverlayBadge)
        btnPermNotif = findViewById(R.id.btnPermNotif)
        btnPermA11y = findViewById(R.id.btnPermA11y)
        btnPermOverlay = findViewById(R.id.btnPermOverlay)

        btnBack = findViewById(R.id.btnOnboardBack)
        btnNext = findViewById(R.id.btnFinishOnboarding)

        etPhone.setText(config.driverPhone.ifBlank { "+91 " })
        etFirstName.setText(config.driverFirstName)

        selectedCategory = VehicleCategory.fromName(config.vehicleCategory)
        val validFuels = VehicleCatalog.fuelOptionsFor(selectedCategory)
        val savedFuel = FuelType.fromName(config.vehicleFuelType)
        selectedFuel = if (savedFuel in validFuels) savedFuel else validFuels.first()

        btnCatBike.setOnClickListener { selectCategory(VehicleCategory.BIKE_SCOOTER) }
        btnCatCar.setOnClickListener { selectCategory(VehicleCategory.CAR) }
        btnCatAuto.setOnClickListener { selectCategory(VehicleCategory.AUTO) }

        btnFuelPetrol.setOnClickListener { selectFuel(FuelType.PETROL) }
        btnFuelCng.setOnClickListener { selectFuel(FuelType.CNG) }
        btnFuelElectric.setOnClickListener { selectFuel(FuelType.ELECTRIC) }
        btnFuelDiesel.setOnClickListener { selectFuel(FuelType.DIESEL) }

        spinnerModel.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position in currentModels.indices) {
                    selectedPreset = currentModels[position]
                    etCustomModel.visibility = if (selectedPreset.isCustom) View.VISIBLE else View.GONE
                    updatePreview()
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnPermNotif.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        btnPermA11y.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        btnPermOverlay.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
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
            val demoOffer = ParsedRideOffer(
                platform = "Uber",
                fareAmount = 45.04,
                currencySymbol = config.currencySymbol,
                pickupKm = 0.2,
                tripKm = 5.2,
                pickupLocation = "New Dhani, Civil Lines",
                dropLocation = "Sarojini Marg, Ashok Nagar",
                durationMin = 13
            )
            val settings = CopilotSettings(
                currencySymbol = config.currencySymbol,
                fuelCostPerKm = selectedPreset.fuelCostPerKm,
                commissionPercent = selectedPreset.commissionPercent,
                minNetPerKm = selectedPreset.minNetPerKm,
                maxDetourKm = config.maxDetourKm,
                targetDestination = "Civil Lines",
                targetPoint = LatLngPoint(26.9050, 75.7870),
                minNetPerHour = selectedPreset.minNetPerHour,
                maxPickupKm = selectedPreset.maxPickupKm,
                maxTripKm = selectedPreset.maxTripKm,
                maxDurationMin = config.maxDurationMin
            )
            val eval = RouteAndProfitCalculator.evaluate(
                demoOffer, settings, LatLngPoint(26.9040, 75.7860), LatLngPoint(26.9065, 75.7880)
            )
            if (config.soundChimesEnabled) {
                OfferSoundPlayer.playForVerdict(this, eval.verdict)
            }
            if (Settings.canDrawOverlays(this)) {
                OfferOverlayService.show(
                    context = this,
                    eval = eval,
                    speak = false,
                    currencySymbol = config.currencySymbol
                )
            } else {
                showInAppBannerPreview(eval)
            }
        }

        val spinnerOnbLang = findViewById<Spinner>(R.id.spinnerOnbLanguage)
        val langLabels = AppStrings.SUPPORTED_LANGUAGES.map { it.label }
        val langAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, langLabels)
        langAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerOnbLang.adapter = langAdapter
        spinnerOnbLang.setSelection(AppStrings.indexOfLang(config.appLanguage), false)
        spinnerOnbLang.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val chosen = AppStrings.SUPPORTED_LANGUAGES.getOrNull(pos)?.code ?: "en"
                if (chosen != config.appLanguage) {
                    config.appLanguage = chosen
                    renderStep()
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

        refreshCategoryAndFuelUi(preserveSavedModel = true)
        renderStep()
    }

    private fun showInAppBannerPreview(eval: OfferEvaluation) {
        val cur = config.currencySymbol
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).roundToInt()
            setPadding(pad, pad, pad, pad)
        }
        val cardWrapper = layoutInflater.inflate(R.layout.overlay_offer_card, root, false)
        val container = cardWrapper.findViewById<LinearLayout>(R.id.overlayContainer)
        val bgRes = when (eval.verdict) {
            DecisionVerdict.ACCEPT -> R.drawable.bg_overlay_green
            DecisionVerdict.MAYBE -> R.drawable.bg_overlay_orange
            DecisionVerdict.DECLINE -> R.drawable.bg_overlay_red
        }
        val actionColor = when (eval.verdict) {
            DecisionVerdict.ACCEPT -> Color.parseColor("#15803D")
            DecisionVerdict.MAYBE -> Color.parseColor("#C2410C")
            DecisionVerdict.DECLINE -> Color.parseColor("#B91C1C")
        }
        container.setBackgroundResource(bgRes)
        cardWrapper.findViewById<TextView>(R.id.tvOverlayHeadline).text = eval.headline
        val netPerKmR = (eval.netPerKm * 10.0).roundToInt() / 10.0
        cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricNet).text = "$cur${eval.netProfit.roundToInt()}"
        cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricPerKm).text = "$cur$netPerKmR"
        val totalKmR = (eval.totalKm * 10.0).roundToInt() / 10.0
        cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricThirdLabel).text = "DISTANCE"
        cardWrapper.findViewById<TextView>(R.id.tvOverlayMetricThird).text = "$totalKmR km"
        cardWrapper.findViewById<TextView>(R.id.tvOverlaySubtitle).text =
            eval.subtitle.substringAfter("\n", eval.subtitle)
        cardWrapper.findViewById<Button>(R.id.btnLogOverlayRide).apply {
            setTextColor(actionColor)
            setOnClickListener {
                Toast.makeText(this@OnboardingActivity, "Preview only — tap Log ✓ on live rides!", Toast.LENGTH_SHORT).show()
            }
        }
        cardWrapper.findViewById<ImageButton>(R.id.btnCloseOverlay).setOnClickListener {
            dialog.dismiss()
        }
        cardWrapper.findViewById<ProgressBar>(R.id.progressOverlayCountdown).progress = 720
        root.addView(cardWrapper)

        val note = TextView(this).apply {
            text = "Preview mode — enable 'Floating Banner Over Apps' in Step 3 to show this live over Google Maps."
            setTextColor(Color.WHITE)
            textSize = 12.5f
            gravity = android.view.Gravity.CENTER
            val hp = (14 * resources.displayMetrics.density).roundToInt()
            val vp = (10 * resources.displayMetrics.density).roundToInt()
            setPadding(hp, vp, hp, vp)
            setBackgroundResource(R.drawable.bg_metric_pill_dark)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (10 * resources.displayMetrics.density).roundToInt()
                marginStart = (12 * resources.displayMetrics.density).roundToInt()
                marginEnd = (12 * resources.displayMetrics.density).roundToInt()
            }
            setOnClickListener { dialog.dismiss() }
        }
        root.addView(note)

        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionCards()
    }

    private fun handleNextClick() {
        tvOnboardError.visibility = View.GONE
        when (currentStep) {
            1 -> {
                val phone = etPhone.text.toString().trim()
                val digitsOnly = phone.filter { it.isDigit() }
                val firstName = etFirstName.text.toString().trim()
                if (digitsOnly.length < 10) {
                    tvOnboardError.text = "Please enter a valid 10-digit mobile number."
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
                if (config.testerAlias == "rapido_test_1" || config.testerAlias.isBlank()) {
                    config.testerAlias = firstName.lowercase().replace(Regex("[^a-z0-9_]"), "_")
                }
                currentStep = 2
                renderStep()
            }
            2 -> {
                VehicleCatalog.applyPresetToConfig(
                    preset = selectedPreset,
                    config = config,
                    customModelName = etCustomModel.text.toString()
                )
                RemoteLogUploader.sendDriverProfileEvent(
                    applicationContext,
                    if (isEditMode) "ProfileUpdated" else "DriverSignup"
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
                if (isEditMode) {
                    finish()
                    return
                }
                currentStep = 4
                renderStep()
            }
            4 -> {
                config.onboardingCompleted = true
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
        val totalSteps = if (isEditMode && currentStep <= 2) 2 else 4
        progressSteps.max = totalSteps
        progressSteps.progress = currentStep.coerceAtMost(totalSteps)
        tvStepCounter.text = "STEP $currentStep OF $totalSteps"

        step1Container.visibility = if (currentStep == 1) View.VISIBLE else View.GONE
        step2Container.visibility = if (currentStep == 2) View.VISIBLE else View.GONE
        step3Container.visibility = if (currentStep == 3) View.VISIBLE else View.GONE
        step4Container.visibility = if (currentStep == 4) View.VISIBLE else View.GONE

        btnBack.visibility = if (currentStep > 1 || isEditMode) View.VISIBLE else View.GONE
        val lang = config.appLanguage
        btnBack.text = AppStrings.onbBackBtn(lang, currentStep == 1 && isEditMode)
        tvOnboardTitle.text = AppStrings.onbTitle(lang, currentStep)
        tvOnboardSubtitle.text = AppStrings.onbSubtitle(lang, currentStep)
        btnNext.text = AppStrings.onbNextBtn(lang, currentStep, isEditMode)
        if (currentStep == 3) refreshPermissionCards()
    }

    private fun refreshPermissionCards() {
        val notifOk = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        val a11yOk = isAccessibilityEnabled()
        val overlayOk = Settings.canDrawOverlays(this)
        val count = listOf(notifOk, a11yOk, overlayOk).count { it }

        tvPermProgressSummary.text = if (count == 3) {
            "✓ All 3 permissions enabled — ready!"
        } else {
            "$count / 3 enabled · 100% read-only"
        }

        updateBadge(tvPermNotifBadge, btnPermNotif, notifOk)
        updateBadge(tvPermA11yBadge, btnPermA11y, a11yOk)
        updateBadge(tvPermOverlayBadge, btnPermOverlay, overlayOk)
    }

    private fun updateBadge(badge: TextView, button: Button, enabled: Boolean) {
        if (enabled) {
            badge.text = "✓ ENABLED"
            badge.setBackgroundResource(R.drawable.bg_badge_green)
            badge.setTextColor(Color.parseColor("#166534"))
            button.text = "Enabled ✓"
            button.alpha = 0.72f
        } else {
            badge.text = "REQUIRED"
            badge.setBackgroundResource(R.drawable.bg_badge_red)
            badge.setTextColor(Color.parseColor("#B91C1C"))
            button.text = "Enable Now"
            button.alpha = 1.0f
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)
        return enabledServices.any { it.resolveInfo.serviceInfo.packageName == packageName }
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
            btn.setTextColor(Color.WHITE)
        } else {
            btn.setBackgroundResource(R.drawable.bg_chip_unselected)
            btn.setTextColor(Color.parseColor("#374151"))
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
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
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
        updatePreview()
    }

    private fun updatePreview() {
        val cur = config.currencySymbol
        val p = selectedPreset
        val energyLabel = if (p.fuelType == FuelType.ELECTRIC) "CHARGING / KM" else "FUEL / KM"
        tvPresetPreviewTitle.text = "Auto-tuned for ${p.name} (${p.fuelType.label})"
        tvPresetFuelLabel.text = energyLabel
        tvPresetFuelVal.text = "$cur${p.fuelCostPerKm}"
        tvPresetCommVal.text = "${p.commissionPercent.toInt()}%"
        tvPresetNetKmVal.text = "≥ $cur${p.minNetPerKm}"
        tvPresetNetHrVal.text = "≥ $cur${p.minNetPerHour.toInt()}/h"
        tvPresetPreview.text = "Pickup near Maps dest: ≤ ${config.maxDetourKm} km & ≤ ${config.maxExtraTargetMin} min · Max trip ${p.maxTripKm.toInt()} km"
    }

    companion object {
        const val EXTRA_EDIT_MODE = "extra_edit_mode"
        const val EXTRA_START_STEP = "extra_start_step"
    }
}
