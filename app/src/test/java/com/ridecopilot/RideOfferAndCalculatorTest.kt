package com.ridecopilot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RideOfferAndCalculatorTest {

    @Test
    fun loadsRemoteParserConfigFromJson() {
        val json = """
            {
              "config_version": "2.3.0",
              "driver_packages": ["com.rapido.captain"],
              "offer_trigger_words": ["captain", "accept"],
              "ignore_ui_labels": ["accept", "rapido"]
            }
        """.trimIndent()

        val cfg = ParserConfig.fromJson(json)
        assertNotNull(cfg)
        assertEquals("2.3.0", cfg?.configVersion)
        assertEquals(setOf("com.rapido.captain"), cfg?.driverPackages)
    }

    @Test
    fun parsesRapidoOfferAndReturnsEnglishHeadline() {
        val lines = listOf(
            "Rapido Captain",
            "₹260",
            "1.0 km away",
            "Indiranagar",
            "8.0 km",
            "Koramangala",
            "Accept"
        )

        val offer = RideOfferParser.parse("com.rapido.captain", lines, ParserConfig.DEFAULT)
        assertNotNull(offer)
        val settings = CopilotSettings(
            currencySymbol = "₹",
            fuelCostPerKm = 3.5,
            commissionPercent = 20.0,
            minNetPerKm = 14.0,
            maxDetourKm = 3.0,
            targetDestination = "Koramangala",
            targetPoint = LatLngPoint(12.9352, 77.6245)
        )
        val eval = RouteAndProfitCalculator.evaluate(
            offer!!,
            settings,
            LatLngPoint(12.9716, 77.5946),
            LatLngPoint(12.9360, 77.6240)
        )
        assertEquals(DecisionVerdict.ACCEPT, eval.verdict)
        assertEquals("ACCEPT · Rapido", eval.headline)
        assertNull(eval.filterReason)
    }

    @Test
    fun parsesCommaDecimalAmountsMetersKmsAndHourMinDurations() {
        val lines = listOf(
            "Ola Driver",
            "₹1,250.50",
            "500 m away",
            "1 hr 15 min",
            "Pickup",
            "Kempegowda International Airport, Bengaluru",
            "Drop",
            "Electronic City Phase 1, Bengaluru",
            "42.5 kms",
            "Accept"
        )
        val offer = RideOfferParser.parse("com.olacabs.driver", lines, ParserConfig.DEFAULT)
        assertNotNull(offer)
        assertEquals("Ola", offer!!.platform)
        assertEquals(1250.50, offer.fareAmount, 0.01)
        assertEquals(0.5, offer.pickupKm, 0.01)
        assertEquals(42.5, offer.tripKm, 0.01)
        assertEquals(75, offer.durationMin)
        assertEquals("Kempegowda International Airport, Bengaluru", offer.pickupLocation)
        assertEquals("Electronic City Phase 1, Bengaluru", offer.dropLocation)
    }

    @Test
    fun ignoresNonOfferScreenLines() {
        val lines = listOf("You are online", "Today's earnings: ₹520", "Battery 80%")
        val offer = RideOfferParser.parse("com.ubercab.driver", lines, ParserConfig.DEFAULT)
        assertNull(offer)
    }

    @Test
    fun parsesMapsNotificationsInEnglishAndFrenchAndSkipsManeuvers() {
        val enRaw = RawMapsNotification(
            title = "Turn left onto MG Road",
            text = "1 hr 15 min (38 km) · ETA 10:45 AM",
            subText = "To Koramangala 4th Block",
            bigText = null,
            infoText = null,
            isOngoing = true
        )
        val enParsed = MapsNotificationParser.parse(enRaw)
        assertNotNull(enParsed)
        assertEquals("Koramangala 4th Block", enParsed!!.destination)
        assertEquals(75, enParsed.etaMinutes)

        val frRaw = RawMapsNotification(
            title = "Tournez à droite",
            text = "18 min · Arrivée à 14:22",
            subText = "Vers Gare de Lyon",
            bigText = null,
            infoText = null,
            isOngoing = true
        )
        val frParsed = MapsNotificationParser.parse(frRaw)
        assertNotNull(frParsed)
        assertEquals("Gare de Lyon", frParsed!!.destination)
        assertEquals(18, frParsed.etaMinutes)

        val nonOngoing = enRaw.copy(isOngoing = false)
        assertNull(MapsNotificationParser.parse(nonOngoing))
    }

    @Test
    fun parsesBillingPromoCodesAndBuildsCheckoutUrl() {
        val json = """
            {
              "config_version": "2.3.0",
              "billing": {
                "trial_days": 7,
                "quarterly_price_inr": 179,
                "yearly_price_inr": 699,
                "checkout_provider": "Dodo Payments",
                "payment_link_quarterly": "https://checkout.dodopayments.com/buy/pdt_test",
                "promo_codes": {
                  "RAPIDO100": { "type": "free_days", "days": 90, "label": "Beta 90d" },
                  "LAUNCH50": { "type": "percent_off", "percent": 50, "label": "50% off" }
                }
              }
            }
        """.trimIndent()

        val cfg = ParserConfig.fromJson(json)
        assertNotNull(cfg)
        assertEquals(179, cfg?.billing?.quarterlyPriceInr)
        assertEquals(699, cfg?.billing?.yearlyPriceInr)
        assertEquals(90, cfg?.billing?.promoCodes?.get("RAPIDO100")?.days)
        assertEquals(90, BillingManager.discountedPrice(179, 50))
        val url = BillingManager.buildCheckoutUrl(
            "https://checkout.dodopayments.com/buy/pdt_test",
            "LAUNCH50",
            "rapido_1"
        )
        assertTrue(url.contains("discount_code=LAUNCH50"))
        assertTrue(BillingManager.isPhoneBlocked("+91 98765 43210", setOf("9876543210")))
        assertFalse(BillingManager.isPhoneBlocked("+91 98765 43210", setOf("9999999999")))
    }

    @Test
    fun computesDashboardStatsAndRoundTripsJson() {
        val now = System.currentTimeMillis()
        val sample = RideLogEntry(
            id = "e1",
            timestampMs = now,
            platform = "Rapido",
            grossFare = 260.0,
            netProfit = 176.0,
            totalKm = 9.1,
            netPerKm = 19.3,
            currencySymbol = "₹",
            verdict = "ACCEPT",
            dropLocation = "Koramangala",
            accepted = true,
            pickupLocation = "Indiranagar",
            mapsDestination = "Koramangala",
            destToPickupKm = 0.4,
            bannerShown = true,
            filterNote = "OK"
        )
        val decoded = RideLogEntry.fromJson(sample.toJson())
        assertNotNull(decoded)
        assertEquals(sample.id, decoded!!.id)
        assertEquals(sample.pickupLocation, decoded.pickupLocation)
        assertEquals(sample.destToPickupKm!!, decoded.destToPickupKm!!, 0.001)

        val entries = listOf(
            sample,
            RideLogEntry("2", now, "Uber", 195.0, 124.5, 9.0, 13.8, "₹", "MAYBE", "HSR Layout", true, bannerShown = true),
            RideLogEntry("3", now, "Rapido", 115.0, 57.0, 10.0, 5.7, "₹", "DECLINE", "Yelahanka", false, bannerShown = false)
        )
        val stats = RideHistoryStore.computeStats(entries, sinceMs = now - 1000L)
        assertEquals(3, stats.seenCount)
        assertEquals(2, stats.acceptedCount)
        assertEquals(1, stats.declinedCount)
        assertEquals(2, stats.shownCount)
        assertEquals(1, stats.filteredOutCount)
        assertEquals(300.5, stats.totalNet, 0.01)
        assertEquals(1, stats.byPlatform["Rapido"]?.first)
        assertEquals(1, stats.byPlatform["Uber"]?.first)
    }

    @Test
    fun alwaysPopulatesFilterReasonForNonAcceptVerdicts() {
        val settings = CopilotSettings(
            currencySymbol = "₹",
            fuelCostPerKm = 3.5,
            commissionPercent = 20.0,
            minNetPerKm = 14.0,
            maxDetourKm = 1.0,
            targetDestination = "Koramangala",
            targetPoint = LatLngPoint(12.9352, 77.6245),
            minNetPerHour = 180.0,
            maxPickupKm = 3.5,
            maxTripKm = 25.0,
            maxDurationMin = 45
        )
        val lowPayOffer = ParsedRideOffer("Uber", 90.0, "₹", 0.5, 8.0, "Indiranagar", "BTM", 20)
        val lowEval = RouteAndProfitCalculator.evaluate(lowPayOffer, settings, null, LatLngPoint(12.9355, 77.6245))
        assertEquals(DecisionVerdict.DECLINE, lowEval.verdict)
        assertNotNull(lowEval.filterReason)

        val slightDetourOffer = ParsedRideOffer("Rapido", 260.0, "₹", 0.5, 8.0, "HSR", "Koramangala", 20)
        val detourEval = RouteAndProfitCalculator.evaluate(slightDetourOffer, settings, null, LatLngPoint(12.9465, 77.6195))
        assertEquals(DecisionVerdict.MAYBE, detourEval.verdict)
        assertNotNull(detourEval.filterReason)
    }

    @Test
    fun declinesRideStuckInHeavyTrafficOrTooFarPickup() {
        val lines = listOf("Rapido Captain", "₹180", "1.0 km away", "5.0 km", "55 min", "Accept")
        val offer = RideOfferParser.parse("com.rapido.captain", lines, ParserConfig.DEFAULT)
        assertNotNull(offer)
        assertEquals(55, offer?.durationMin)

        val settings = CopilotSettings(
            currencySymbol = "₹",
            fuelCostPerKm = 3.5,
            commissionPercent = 20.0,
            minNetPerKm = 14.0,
            maxDetourKm = 3.0,
            targetDestination = "Koramangala",
            targetPoint = null,
            minNetPerHour = 180.0,
            maxPickupKm = 3.5,
            maxTripKm = 25.0,
            maxDurationMin = 45
        )
        val eval = RouteAndProfitCalculator.evaluate(offer!!, settings, null, null)
        assertEquals(DecisionVerdict.DECLINE, eval.verdict)
        assertNotNull(eval.filterReason)
    }

    @Test
    fun parsesTomTomSummaryAndRefinesGreenOffer() {
        val sample = """
            {
              "routes": [
                {
                  "summary": {
                    "lengthInMeters": 6200,
                    "travelTimeInSeconds": 2400,
                    "trafficDelayInSeconds": 900
                  }
                }
              ]
            }
        """.trimIndent()
        val leg = TomTomTrafficClient.parseSummaryJson(sample)
        assertNotNull(leg)
        assertEquals(40, leg?.travelTimeMin)
        assertEquals(15, leg?.trafficDelayMin)

        val baseGreen = OfferEvaluation(
            verdict = DecisionVerdict.ACCEPT,
            platform = "Rapido",
            grossFare = 260.0,
            netProfit = 176.0,
            totalKm = 9.1,
            netPerKm = 19.3,
            detourKm = 1.2,
            headline = "ACCEPT · Rapido",
            subtitle = "19.3 ₹/km net · Profit 176 ₹ (9.1 km)\nOn your route (+1.2 km)",
            voiceText = "Accept, 19 per kilometer",
            estimatedMinutes = 20
        )
        val declined = TomTomTrafficClient.refineGreenEvaluation(
            baseEval = baseGreen,
            destToPickup = leg!!,
            maxPickupTrafficMin = 5,
            pickupName = "Koramangala 4th Block"
        )
        assertEquals(DecisionVerdict.DECLINE, declined.verdict)

        val maybe = TomTomTrafficClient.refineGreenEvaluation(
            baseEval = baseGreen,
            destToPickup = TrafficLegSummary(travelTimeMin = 6, trafficDelayMin = 2, distanceKm = 1.5),
            maxPickupTrafficMin = 5,
            pickupName = "HSR"
        )
        assertEquals(DecisionVerdict.MAYBE, maybe.verdict)

        val confirmed = TomTomTrafficClient.refineGreenEvaluation(
            baseEval = baseGreen,
            destToPickup = TrafficLegSummary(travelTimeMin = 3, trafficDelayMin = 0, distanceKm = 0.8),
            maxPickupTrafficMin = 5,
            pickupName = "Koramangala"
        )
        assertEquals(DecisionVerdict.ACCEPT, confirmed.verdict)
    }

    @Test
    fun parsesRealRapidoBikeBoostOverlayFromJaipur() {
        val lines = listOf(
            "Bike Boost",
            "₹19 (Cash)",
            "0.7 km",
            "Swej Farm_JAI - Mahatma Jyoti Rao Phoole University, E-300, Bhagawan Marg, near Sanjevni Hospital, Ganesh Nagar, Govindpuri, Jaipur, Jaipur Nagar Nigam A...",
            "1.4 km",
            "Swej Farm_JAI - PANKHWALA SWEETS, New Sanganer Road, Vivek Vihar, Shyam Nagar, Jaipur, Rajasthan, India",
            "Accept"
        )
        val offer = RideOfferParser.parse("com.rapido.captain", lines, ParserConfig.DEFAULT)
        assertNotNull(offer)
        assertEquals(19.0, offer!!.fareAmount, 0.01)
        assertEquals(0.7, offer.pickupKm, 0.01)
        assertEquals(1.4, offer.tripKm, 0.01)
        assertTrue(offer.pickupLocation!!.startsWith("Mahatma Jyoti Rao Phoole University"))
        assertTrue(offer.dropLocation!!.startsWith("PANKHWALA SWEETS"))
    }

    @Test
    fun parsesRealUberBikeSaverOverlayFromJaipur() {
        val lines = listOf(
            "Bike Saver - 0% Tax",
            "Exclusive",
            "₹45.04",
            "Cash payment",
            "★ 4.81",
            "2 min (0.2 km)",
            "New Dhani, Shanti Nagar, Civil Lines, Jaipur, 302006",
            "11 mins (5.2 km)",
            "C54 Sarojini Marg, Ashok Nagar, Jaipur, 302001",
            "Confirm"
        )
        val offer = RideOfferParser.parse("com.ubercab.driver", lines, ParserConfig.DEFAULT)
        assertNotNull(offer)
        assertEquals(45.04, offer!!.fareAmount, 0.01)
        assertEquals(0.2, offer.pickupKm, 0.01)
        assertEquals(5.2, offer.tripKm, 0.01)
        assertEquals(13, offer.durationMin)
        assertEquals("New Dhani, Shanti Nagar, Civil Lines, Jaipur, 302006", offer.pickupLocation)
        assertEquals("C54 Sarojini Marg, Ashok Nagar, Jaipur, 302001", offer.dropLocation)
    }

    @Test
    fun vehicleCatalogAndAppStringsCoverAllOptionsIncludingFrench() {
        val bikeEvModels = VehicleCatalog.modelsFor(VehicleCategory.BIKE_SCOOTER, FuelType.ELECTRIC)
        val carEvModels = VehicleCatalog.modelsFor(VehicleCategory.CAR, FuelType.ELECTRIC)
        val autoEvModels = VehicleCatalog.modelsFor(VehicleCategory.AUTO, FuelType.ELECTRIC)
        assertTrue(bikeEvModels.any { it.id == "ola_s1" })
        assertTrue(carEvModels.any { it.id == "tata_xprest_ev" })
        assertTrue(autoEvModels.any { it.id == "mahindra_treo_ev" })

        assertTrue(AppStrings.SUPPORTED_LANGUAGES.any { it.code == "fr" })
        for (opt in AppStrings.SUPPORTED_LANGUAGES) {
            assertTrue(AppStrings.tabDashboard(opt.code).isNotBlank())
            assertTrue(AppStrings.copilotActive(opt.code).isNotBlank())
            assertTrue(AppStrings.onbTitle(opt.code, 1).isNotBlank())
            assertNotNull(AppStrings.ttsLocale(opt.code))
        }

        val olaEv = VehicleCatalog.findById("ola_s1")!!
        val settings = CopilotSettings(
            currencySymbol = "₹",
            fuelCostPerKm = olaEv.fuelCostPerKm,
            commissionPercent = olaEv.commissionPercent,
            minNetPerKm = olaEv.minNetPerKm,
            maxDetourKm = 1.0,
            targetDestination = "Civil Lines, Jaipur",
            targetPoint = LatLngPoint(26.9050, 75.7870),
            minNetPerHour = olaEv.minNetPerHour,
            maxPickupKm = olaEv.maxPickupKm,
            maxTripKm = olaEv.maxTripKm,
            maxDurationMin = 45
        )
        val offer = ParsedRideOffer(
            platform = "Uber",
            fareAmount = 45.04,
            currencySymbol = "₹",
            pickupKm = 0.2,
            tripKm = 5.2,
            pickupLocation = "New Dhani, Shanti Nagar, Civil Lines, Jaipur, 302006",
            dropLocation = "C54 Sarojini Marg, Ashok Nagar, Jaipur, 302001",
            durationMin = 13
        )
        val eval = RouteAndProfitCalculator.evaluate(
            offer = offer,
            settings = settings,
            currentPoint = LatLngPoint(26.9040, 75.7860),
            pickupPoint = LatLngPoint(26.9065, 75.7880)
        )
        assertEquals(DecisionVerdict.ACCEPT, eval.verdict)
    }

    @Test
    fun parsesMapsNotificationsByCategoryAndMapsUiDirectionsAndNavigation() {
        val navCategoryRaw = RawMapsNotification(
            title = "Head south on MG Road",
            text = "14 min (4.8 km) · 16:20 ETA",
            subText = null,
            bigText = null,
            infoText = null,
            isOngoing = false,
            textLines = listOf("Heading to Indiranagar Metro Station"),
            channelId = "1_foreground_1",
            category = "navigation"
        )
        val parsedNotif = MapsNotificationParser.parse(navCategoryRaw)
        assertNotNull(parsedNotif)
        assertEquals("Indiranagar Metro Station", parsedNotif!!.destination)
        assertEquals(14, parsedNotif.etaMinutes)

        val enDirectionsNodes = listOf(
            MapsUiNode("com.google.android.apps.maps:id/directions_endpoint_textbox", "Your location", "Start location Your location"),
            MapsUiNode("com.google.android.apps.maps:id/directions_endpoint_textbox", "Kempegowda International Airport", "Destination Kempegowda International Airport"),
            MapsUiNode(null, "48 min (34 km)", null),
            MapsUiNode(null, "Start", "Start navigation")
        )
        val parsedEnUi = MapsUiParser.parse(enDirectionsNodes)
        assertNotNull(parsedEnUi)
        assertEquals("Kempegowda International Airport", parsedEnUi!!.destination)
        assertEquals(48, parsedEnUi.etaMinutes)

        val frDirectionsNodes = listOf(
            MapsUiNode(null, "Votre position", null),
            MapsUiNode(null, "Tour Eiffel, Paris", null),
            MapsUiNode(null, "22 min (7,1 km)", null),
            MapsUiNode(null, "Démarrer", null)
        )
        val parsedFrUi = MapsUiParser.parse(frDirectionsNodes)
        assertNotNull(parsedFrUi)
        assertEquals("Tour Eiffel, Paris", parsedFrUi!!.destination)
        assertEquals(22, parsedFrUi.etaMinutes)
    }

    @Test
    fun ignoresCurrentStreetAndOriginInMapsNotificationsAndUi() {
        val currentRoadNotif = RawMapsNotification(
            title = "Amphitheatre Pkwy",
            text = "12 min (4.2 km) · ETA 3:29 AM",
            subText = "Amphitheatre Pkwy",
            bigText = "toward Shoreline Blvd",
            infoText = null,
            isOngoing = true,
            textLines = listOf("Amphitheatre Pkwy")
        )
        val parsedNotif = MapsNotificationParser.parse(currentRoadNotif)
        assertNotNull(parsedNotif)
        assertEquals(null, parsedNotif!!.destination)
        assertEquals("3:29 AM", parsedNotif.eta)

        val originOnlyUi = listOf(
            MapsUiNode("com.google.android.apps.maps:id/directions_endpoint_textbox", "Amphitheatre Pkwy", "Start location Amphitheatre Pkwy"),
            MapsUiNode(null, "12 min (4.2 km)", null),
            MapsUiNode(null, "Start", "Start navigation")
        )
        val parsedUi = MapsUiParser.parse(originOnlyUi)
        assertNotNull(parsedUi)
        assertEquals(null, parsedUi!!.destination)
    }
}
