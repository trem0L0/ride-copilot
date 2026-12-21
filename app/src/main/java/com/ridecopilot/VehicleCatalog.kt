package com.ridecopilot

enum class VehicleCategory(val label: String) {
    BIKE_SCOOTER("Bike / Scooter"),
    CAR("Car / Cab"),
    AUTO("Auto (3-Wheeler)");

    companion object {
        fun fromName(raw: String): VehicleCategory =
            values().firstOrNull { it.name == raw } ?: BIKE_SCOOTER
    }
}

enum class FuelType(val label: String) {
    PETROL("Petrol"),
    CNG("CNG"),
    DIESEL("Diesel"),
    ELECTRIC("Electric (EV)");

    companion object {
        fun fromName(raw: String): FuelType =
            values().firstOrNull { it.name == raw } ?: PETROL
    }
}

data class VehicleModelPreset(
    val id: String,
    val name: String,
    val category: VehicleCategory,
    val fuelType: FuelType,
    val mileageLabel: String,
    val fuelCostPerKm: Double,
    val commissionPercent: Double,
    val minNetPerKm: Double,
    val minNetPerHour: Double,
    val maxPickupKm: Double,
    val maxTripKm: Double,
    val isCustom: Boolean = false
) {
    fun displayLabel(): String = if (isCustom) name else "$name ($mileageLabel)"

    val defaultMileage: Double
        get() {
            val num = Regex("""(\d+(?:\.\d+)?)""").find(mileageLabel)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (num != null && num > 0.0) return num
            return when (category) {
                VehicleCategory.BIKE_SCOOTER -> if (fuelType == FuelType.ELECTRIC) 105.0 else 55.0
                VehicleCategory.AUTO -> if (fuelType == FuelType.ELECTRIC) 125.0 else 34.0
                VehicleCategory.CAR -> when (fuelType) {
                    FuelType.ELECTRIC -> 220.0
                    FuelType.CNG -> 28.0
                    FuelType.DIESEL -> 18.0
                    FuelType.PETROL -> 20.0
                }
            }
        }

    val defaultFuelPrice: Double
        get() = when (fuelType) {
            FuelType.PETROL -> 105.0
            FuelType.DIESEL -> 95.0
            FuelType.CNG -> 90.0
            FuelType.ELECTRIC -> when (category) {
                VehicleCategory.BIKE_SCOOTER -> 40.0
                VehicleCategory.AUTO -> 70.0
                VehicleCategory.CAR -> 270.0
            }
        }

    val defaultPurchasePrice: Double
        get() = when (id) {
            "activa_6g" -> 95_000.0
            "splendor_plus" -> 90_000.0
            "honda_shine" -> 98_000.0
            "tvs_jupiter" -> 92_000.0
            "bajaj_platina" -> 82_000.0
            "suzuki_access" -> 102_000.0
            "hero_hf_deluxe" -> 75_000.0
            "tvs_raider" -> 115_000.0
            "ola_s1" -> 135_000.0
            "ather_450x" -> 145_000.0
            "tvs_iqube" -> 130_000.0
            "bajaj_chetak_ev" -> 135_000.0
            "vida_v1" -> 125_000.0
            "yulu_bounce_ev" -> 75_000.0
            "wagonr_cng" -> 750_000.0
            "dzire_cng" -> 880_000.0
            "aura_cng" -> 860_000.0
            "ertiga_cng" -> 1_250_000.0
            "tigor_cng" -> 850_000.0
            "dzire_petrol" -> 800_000.0
            "wagonr_petrol" -> 680_000.0
            "swift_baleno" -> 820_000.0
            "innova_crysta" -> 2_400_000.0
            "dzire_diesel" -> 950_000.0
            "tata_xprest_ev" -> 1_350_000.0
            "tata_tigor_ev" -> 1_300_000.0
            "tata_nexon_ev" -> 1_550_000.0
            "byd_e6_mg_zs" -> 2_200_000.0
            "citroen_ec3" -> 1_250_000.0
            "bajaj_re_cng" -> 260_000.0
            "piaggio_ape_cng" -> 275_000.0
            "mahindra_treo_ev" -> 340_000.0
            "bajaj_etec_ev" -> 360_000.0
            "piaggio_ecity_ev" -> 330_000.0
            else -> when (category) {
                VehicleCategory.BIKE_SCOOTER -> if (fuelType == FuelType.ELECTRIC) 125_000.0 else 95_000.0
                VehicleCategory.AUTO -> if (fuelType == FuelType.ELECTRIC) 340_000.0 else 265_000.0
                VehicleCategory.CAR -> if (fuelType == FuelType.ELECTRIC) 1_350_000.0 else 850_000.0
            }
        }
}

object VehicleCatalog {

    val allModels: List<VehicleModelPreset> = listOf(
        // --- BIKE / SCOOTER : PETROL ---
        VehicleModelPreset("activa_6g", "Honda Activa 6G / 125", VehicleCategory.BIKE_SCOOTER, FuelType.PETROL, "~50 km/L", 2.1, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("splendor_plus", "Hero Splendor+", VehicleCategory.BIKE_SCOOTER, FuelType.PETROL, "~65 km/L", 1.6, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("honda_shine", "Honda Shine 125", VehicleCategory.BIKE_SCOOTER, FuelType.PETROL, "~55 km/L", 1.9, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("tvs_jupiter", "TVS Jupiter 110 / 125", VehicleCategory.BIKE_SCOOTER, FuelType.PETROL, "~50 km/L", 2.1, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("bajaj_platina", "Bajaj Platina 110", VehicleCategory.BIKE_SCOOTER, FuelType.PETROL, "~70 km/L", 1.5, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("suzuki_access", "Suzuki Access 125", VehicleCategory.BIKE_SCOOTER, FuelType.PETROL, "~48 km/L", 2.2, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("hero_hf_deluxe", "Hero HF Deluxe", VehicleCategory.BIKE_SCOOTER, FuelType.PETROL, "~65 km/L", 1.6, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("tvs_raider", "TVS Raider / Apache", VehicleCategory.BIKE_SCOOTER, FuelType.PETROL, "~52 km/L", 2.0, 10.0, 5.5, 120.0, 3.0, 18.0),

        // --- BIKE / SCOOTER : ELECTRIC (EV) ---
        VehicleModelPreset("ola_s1", "Ola S1 Pro / S1 Air", VehicleCategory.BIKE_SCOOTER, FuelType.ELECTRIC, "~115 km/chg EV", 0.35, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("ather_450x", "Ather 450X / Rizta", VehicleCategory.BIKE_SCOOTER, FuelType.ELECTRIC, "~105 km/chg EV", 0.35, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("tvs_iqube", "TVS iQube", VehicleCategory.BIKE_SCOOTER, FuelType.ELECTRIC, "~100 km/chg EV", 0.35, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("bajaj_chetak_ev", "Bajaj Chetak EV", VehicleCategory.BIKE_SCOOTER, FuelType.ELECTRIC, "~110 km/chg EV", 0.40, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("vida_v1", "Hero Vida V1", VehicleCategory.BIKE_SCOOTER, FuelType.ELECTRIC, "~100 km/chg EV", 0.35, 10.0, 5.0, 120.0, 3.0, 18.0),
        VehicleModelPreset("yulu_bounce_ev", "Yulu / Bounce Infinity EV", VehicleCategory.BIKE_SCOOTER, FuelType.ELECTRIC, "Swappable EV", 0.40, 10.0, 5.0, 120.0, 3.0, 18.0),

        // --- CAR / CAB : CNG ---
        VehicleModelPreset("wagonr_cng", "Maruti WagonR CNG", VehicleCategory.CAR, FuelType.CNG, "~32 km/kg CNG", 2.6, 20.0, 13.0, 220.0, 3.5, 35.0),
        VehicleModelPreset("dzire_cng", "Maruti Dzire Tour S CNG", VehicleCategory.CAR, FuelType.CNG, "~31 km/kg CNG", 2.7, 20.0, 14.0, 240.0, 3.5, 35.0),
        VehicleModelPreset("aura_cng", "Hyundai Aura CNG", VehicleCategory.CAR, FuelType.CNG, "~28 km/kg CNG", 3.0, 20.0, 14.0, 240.0, 3.5, 35.0),
        VehicleModelPreset("ertiga_cng", "Maruti Ertiga CNG", VehicleCategory.CAR, FuelType.CNG, "~26 km/kg CNG", 3.3, 20.0, 16.0, 280.0, 4.0, 40.0),
        VehicleModelPreset("tigor_cng", "Tata Tigor CNG", VehicleCategory.CAR, FuelType.CNG, "~26 km/kg CNG", 3.2, 20.0, 14.0, 240.0, 3.5, 35.0),

        // --- CAR / CAB : PETROL ---
        VehicleModelPreset("dzire_petrol", "Maruti Dzire Petrol", VehicleCategory.CAR, FuelType.PETROL, "~21 km/L", 5.0, 20.0, 15.0, 240.0, 3.5, 35.0),
        VehicleModelPreset("wagonr_petrol", "Maruti WagonR Petrol", VehicleCategory.CAR, FuelType.PETROL, "~22 km/L", 4.8, 20.0, 14.0, 220.0, 3.5, 35.0),
        VehicleModelPreset("swift_baleno", "Maruti Swift / Baleno Petrol", VehicleCategory.CAR, FuelType.PETROL, "~20 km/L", 5.2, 20.0, 15.0, 240.0, 3.5, 35.0),

        // --- CAR / CAB : DIESEL ---
        VehicleModelPreset("innova_crysta", "Toyota Innova Crysta Diesel", VehicleCategory.CAR, FuelType.DIESEL, "~13 km/L", 7.2, 20.0, 20.0, 350.0, 4.0, 45.0),
        VehicleModelPreset("dzire_diesel", "Maruti Dzire / Etios Diesel", VehicleCategory.CAR, FuelType.DIESEL, "~22 km/L", 4.2, 20.0, 15.0, 240.0, 3.5, 35.0),

        // --- CAR / CAB : ELECTRIC (EV) ---
        VehicleModelPreset("tata_xprest_ev", "Tata XPRES-T EV", VehicleCategory.CAR, FuelType.ELECTRIC, "~213 km/chg EV", 1.2, 20.0, 12.0, 240.0, 3.5, 35.0),
        VehicleModelPreset("tata_tigor_ev", "Tata Tigor EV", VehicleCategory.CAR, FuelType.ELECTRIC, "~220 km/chg EV", 1.2, 20.0, 12.0, 240.0, 3.5, 35.0),
        VehicleModelPreset("tata_nexon_ev", "Tata Nexon EV", VehicleCategory.CAR, FuelType.ELECTRIC, "~260 km/chg EV", 1.3, 20.0, 13.0, 250.0, 3.5, 35.0),
        VehicleModelPreset("byd_e6_mg_zs", "BYD e6 / MG ZS EV", VehicleCategory.CAR, FuelType.ELECTRIC, "~350 km/chg EV", 1.5, 20.0, 15.0, 280.0, 4.0, 40.0),
        VehicleModelPreset("citroen_ec3", "Citroen eC3 EV", VehicleCategory.CAR, FuelType.ELECTRIC, "~230 km/chg EV", 1.2, 20.0, 12.0, 240.0, 3.5, 35.0),

        // --- AUTO (3-WHEELER) : CNG / ELECTRIC ---
        VehicleModelPreset("bajaj_re_cng", "Bajaj RE Compact CNG", VehicleCategory.AUTO, FuelType.CNG, "~35 km/kg CNG", 2.3, 15.0, 10.0, 160.0, 3.0, 20.0),
        VehicleModelPreset("piaggio_ape_cng", "Piaggio Ape City CNG", VehicleCategory.AUTO, FuelType.CNG, "~33 km/kg CNG", 2.4, 15.0, 10.0, 160.0, 3.0, 20.0),
        VehicleModelPreset("mahindra_treo_ev", "Mahindra Treo EV", VehicleCategory.AUTO, FuelType.ELECTRIC, "~125 km/chg EV", 0.55, 15.0, 9.0, 160.0, 3.0, 20.0),
        VehicleModelPreset("bajaj_etec_ev", "Bajaj RE E-Tec 9.0 EV", VehicleCategory.AUTO, FuelType.ELECTRIC, "~140 km/chg EV", 0.55, 15.0, 9.0, 160.0, 3.0, 20.0),
        VehicleModelPreset("piaggio_ecity_ev", "Piaggio Ape E-City EV", VehicleCategory.AUTO, FuelType.ELECTRIC, "~110 km/chg EV", 0.55, 15.0, 9.0, 160.0, 3.0, 20.0)
    )

    fun fuelOptionsFor(category: VehicleCategory): List<FuelType> = when (category) {
        VehicleCategory.BIKE_SCOOTER -> listOf(FuelType.PETROL, FuelType.ELECTRIC)
        VehicleCategory.CAR -> listOf(FuelType.CNG, FuelType.PETROL, FuelType.ELECTRIC, FuelType.DIESEL)
        VehicleCategory.AUTO -> listOf(FuelType.CNG, FuelType.ELECTRIC)
    }

    fun modelsFor(category: VehicleCategory, fuelType: FuelType): List<VehicleModelPreset> {
        val matches = allModels.filter { it.category == category && it.fuelType == fuelType }
        val fallback = customPresetFor(category, fuelType)
        return matches + fallback
    }

    fun customPresetFor(category: VehicleCategory, fuelType: FuelType): VehicleModelPreset = when (category) {
        VehicleCategory.BIKE_SCOOTER -> if (fuelType == FuelType.ELECTRIC) {
            VehicleModelPreset("custom_bike_ev", "Other Electric Bike / Scooter", category, fuelType, "Custom EV", 0.40, 10.0, 5.0, 120.0, 3.0, 18.0, isCustom = true)
        } else {
            VehicleModelPreset("custom_bike_petrol", "Other Petrol Bike / Scooter", category, fuelType, "Custom Petrol", 2.0, 10.0, 5.0, 120.0, 3.0, 18.0, isCustom = true)
        }
        VehicleCategory.CAR -> when (fuelType) {
            FuelType.ELECTRIC -> VehicleModelPreset("custom_car_ev", "Other Electric Car (EV)", category, fuelType, "Custom EV", 1.3, 20.0, 12.0, 240.0, 3.5, 35.0, isCustom = true)
            FuelType.CNG -> VehicleModelPreset("custom_car_cng", "Other CNG Car", category, fuelType, "Custom CNG", 2.8, 20.0, 14.0, 240.0, 3.5, 35.0, isCustom = true)
            FuelType.DIESEL -> VehicleModelPreset("custom_car_diesel", "Other Diesel Car", category, fuelType, "Custom Diesel", 4.8, 20.0, 15.0, 240.0, 3.5, 35.0, isCustom = true)
            FuelType.PETROL -> VehicleModelPreset("custom_car_petrol", "Other Petrol Car", category, fuelType, "Custom Petrol", 5.0, 20.0, 15.0, 240.0, 3.5, 35.0, isCustom = true)
        }
        VehicleCategory.AUTO -> if (fuelType == FuelType.ELECTRIC) {
            VehicleModelPreset("custom_auto_ev", "Other Electric Auto (EV)", category, fuelType, "Custom EV", 0.55, 15.0, 9.0, 160.0, 3.0, 20.0, isCustom = true)
        } else {
            VehicleModelPreset("custom_auto_cng", "Other CNG Auto", category, fuelType, "Custom CNG", 2.4, 15.0, 10.0, 160.0, 3.0, 20.0, isCustom = true)
        }
    }

    fun findById(id: String): VehicleModelPreset? = allModels.firstOrNull { it.id == id }

    fun defaultRentalWeekly(category: VehicleCategory): Double = when (category) {
        VehicleCategory.BIKE_SCOOTER -> 1_800.0
        VehicleCategory.AUTO -> 3_000.0
        VehicleCategory.CAR -> 3_500.0
    }

    fun defaultRentalMonthly(category: VehicleCategory): Double = when (category) {
        VehicleCategory.BIKE_SCOOTER -> 6_500.0
        VehicleCategory.AUTO -> 12_000.0
        VehicleCategory.CAR -> 14_000.0
    }

    fun computeFuelCostPerKm(mileage: Double, fuelPrice: Double, fallback: Double): Double {
        if (mileage <= 0.0 || fuelPrice < 0.0) return fallback
        return Math.round((fuelPrice / mileage) * 100.0) / 100.0
    }

    fun applyPresetToConfig(
        preset: VehicleModelPreset,
        config: ConfigStore,
        customModelName: String = "",
        mileageOverride: Double? = null,
        fuelPriceOverride: Double? = null,
        ownership: String? = null,
        rentalPeriod: String? = null,
        rentalCost: Double? = null,
        purchasePrice: Double? = null
    ) {
        val effMileage = mileageOverride?.takeIf { it > 0.0 } ?: preset.defaultMileage
        val effFuelPrice = fuelPriceOverride?.takeIf { it >= 0.0 } ?: preset.defaultFuelPrice
        val computedFuelPerKm = computeFuelCostPerKm(effMileage, effFuelPrice, preset.fuelCostPerKm)

        config.vehicleCategory = preset.category.name
        config.vehicleFuelType = preset.fuelType.name
        config.vehicleModelId = preset.id
        config.vehicleModelName = if (preset.isCustom && customModelName.isNotBlank()) {
            customModelName.trim()
        } else {
            preset.name
        }
        config.vehicleMileage = effMileage
        config.fuelUnitPrice = effFuelPrice
        config.fuelCostPerKm = computedFuelPerKm
        config.commissionPercent = preset.commissionPercent
        config.minNetPerKm = preset.minNetPerKm
        config.minNetPerHour = preset.minNetPerHour
        config.maxPickupKm = preset.maxPickupKm
        config.maxTripKm = preset.maxTripKm
        if (ownership != null) config.vehicleOwnership = ownership
        if (rentalPeriod != null) config.vehicleRentalPeriod = rentalPeriod
        if (rentalCost != null && rentalCost >= 0.0) config.vehicleRentalCost = rentalCost
        if (purchasePrice != null && purchasePrice >= 0.0) config.vehiclePurchasePrice = purchasePrice
    }
}
