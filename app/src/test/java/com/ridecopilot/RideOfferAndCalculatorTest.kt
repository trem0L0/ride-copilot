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
    fun vehicleCatalogAndAppStringsCoverAllTenLanguagesWithoutFrench() {
        val bikeEvModels = VehicleCatalog.modelsFor(VehicleCategory.BIKE_SCOOTER, FuelType.ELECTRIC)
        val carEvModels = VehicleCatalog.modelsFor(VehicleCategory.CAR, FuelType.ELECTRIC)
        val autoEvModels = VehicleCatalog.modelsFor(VehicleCategory.AUTO, FuelType.ELECTRIC)
        assertTrue(bikeEvModels.any { it.id == "ola_s1" })
        assertTrue(carEvModels.any { it.id == "tata_xprest_ev" })
        assertTrue(autoEvModels.any { it.id == "mahindra_treo_ev" })

        assertEquals(10, AppStrings.SUPPORTED_LANGUAGES.size)
        assertFalse(AppStrings.SUPPORTED_LANGUAGES.any { it.code == "fr" })
        assertEquals("en", AppStrings.normalizeLang("fr"))
        assertEquals("hi", AppStrings.normalizeLang("HI"))
        for (opt in AppStrings.SUPPORTED_LANGUAGES) {
            val l = opt.code
            assertTrue(AppStrings.tabDashboard(l).isNotBlank())
            assertTrue(AppStrings.tabSettings(l).isNotBlank())
            assertTrue(AppStrings.tabPro(l).isNotBlank())
            assertTrue(AppStrings.tabFeedback(l).isNotBlank())
            assertTrue(AppStrings.copilotActive(l).isNotBlank())
            assertTrue(AppStrings.onbTitle(l, 1).isNotBlank())
            assertTrue(AppStrings.feedbackTitle(l).isNotBlank())
            assertTrue(AppStrings.feedbackSubtitle(l).isNotBlank())
            assertTrue(AppStrings.feedbackSendBtn(l).isNotBlank())
            assertTrue(AppStrings.feedbackWhatsAppBtn(l).isNotBlank())
            assertTrue(AppStrings.updateTitle(l).isNotBlank())
            assertTrue(AppStrings.updateDownloadBtn(l, "2.4.1").isNotBlank())
            assertNotNull(AppStrings.ttsLocale(l))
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

    @Test
    fun parsesActiveTripDestinationFromUberRapidoAndIgnoresIdleOrPickup() {
        val uberActiveLines = listOf(
            "Uber Driver",
            "On trip",
            "Drop-off",
            "Koramangala 4th Block, Bengaluru",
            "Navigate",
            "Slide to complete"
        )
        val uberDest = ActiveTripDestinationParser.parse("com.ubercab.driver", uberActiveLines)
        assertNotNull(uberDest)
        assertEquals("Uber", uberDest!!.platform)
        assertEquals("Koramangala 4th Block, Bengaluru", uberDest.destination)

        val rapidoInlineLines = listOf(
            "Rapido Captain",
            "Dropping off: Indiranagar 100ft Road",
            "Call customer",
            "Complete ride"
        )
        val rapidoDest = ActiveTripDestinationParser.parse("com.rapido.captain", rapidoInlineLines)
        assertNotNull(rapidoDest)
        assertEquals("Rapido", rapidoDest!!.platform)
        assertEquals("Indiranagar 100ft Road", rapidoDest.destination)

        val frUberLines = listOf(
            "Uber Driver",
            "Dépose : Gare de Lyon, Paris",
            "Naviguer"
        )
        val frDest = ActiveTripDestinationParser.parse("com.ubercab.driver", frUberLines)
        assertNotNull(frDest)
        assertEquals("Gare de Lyon, Paris", frDest!!.destination)

        val idleLines = listOf("You are online", "Finding trips", "Today's earnings: ₹420")
        assertNull(ActiveTripDestinationParser.parse("com.ubercab.driver", idleLines))
    }

    @Test
    fun detectsStartingNavigationIgnoresSpuriousUiClockAndSupportsHindiMaps() {
        val startingRaw = RawMapsNotification(
            title = "Starting navigation…",
            text = null,
            subText = null,
            bigText = null,
            infoText = null,
            isOngoing = true,
            category = "navigation"
        )
        assertTrue(MapsNotificationParser.isStartingNavigationNotification(startingRaw))

        val navUiWithSpuriousClock = listOf(
            MapsUiNode("com.google.android.apps.maps:id/top_cue_text", "toward Amphitheatre Pkwy", null),
            MapsUiNode(null, "8:00 AM", null),
            MapsUiNode("com.google.android.apps.maps:id/nav_search_fab_button", "Search along route", null),
            MapsUiNode(null, "Exit navigation", null)
        )
        val parsedNoSpuriousEta = MapsUiParser.parse(navUiWithSpuriousClock)
        assertNull(parsedNoSpuriousEta)

        val hindiDirections = listOf(
            MapsUiNode(null, "आपकी जगह", null),
            MapsUiNode(null, "इंदिरा नगर मेट्रो स्टेशन", null),
            MapsUiNode(null, "शुरू करें", null)
        )
        val parsedHindi = MapsUiParser.parse(hindiDirections)
        assertNotNull(parsedHindi)
        assertEquals("इंदिरा नगर मेट्रो स्टेशन", parsedHindi!!.destination)
    }

    @Test
    fun remoteConfigSupportsFullOverridesTelemetryTuningAndCustomPlatforms() {
        val json = """
            {
              "config_version": "2.4.0",
              "driver_packages": ["com.bolt.driver", "com.heetch.driver"],
              "platform_names": {
                "com.bolt.driver": "Bolt",
                "com.heetch.driver": "Heetch"
              },
              "offer_trigger_words": ["accepter", "bolt"],
              "ignore_ui_labels": ["accepter", "bolt"],
              "tomtom_enabled": false,
              "tomtom_api_key": "",
              "telemetry": {
                "enabled": true,
                "log_webhook_url": "https://logs.tafer.app/ingest",
                "force_debug_logs": true,
                "heartbeat_interval_sec": 120,
                "offer_dedupe_sec": 5,
                "max_offline_queue_size": 200
              },
              "app_tuning": {
                "config_refresh_interval_sec": 180,
                "foreground_refresh_interval_sec": 45,
                "overlay_display_duration_ms": 15000,
                "maybe_pay_ratio": 0.80,
                "maybe_detour_multiplier": 1.5,
                "tomtom_decline_multiplier": 1.6,
                "bottom_overlay_platforms": ["rapido", "bolt"],
                "default_settings": {
                  "currency_symbol": "€",
                  "min_net_per_km": 1.8
                }
              },
              "billing": {
                "currency_symbol": "€",
                "promo_codes": {}
              }
            }
        """.trimIndent()

        val cfg = ParserConfig.fromJson(json)
        assertNotNull(cfg)
        assertEquals("Bolt", cfg!!.resolvePlatformName("com.bolt.driver"))
        assertEquals("Heetch", cfg.resolvePlatformName("com.heetch.driver"))
        assertEquals(listOf("accepter", "bolt"), cfg.offerTriggerWords)
        assertFalse("ride" in cfg.offerTriggerWords)
        assertTrue(cfg.billing.promoCodes.isEmpty())
        assertEquals("€", cfg.billing.currencySymbol)
        assertFalse(cfg.tomtomEnabled)
        assertEquals("", cfg.tomtomApiKey)
        assertEquals("https://logs.tafer.app/ingest", cfg.telemetry.logWebhookUrl)
        assertTrue(cfg.telemetry.forceDebugLogs)
        assertEquals(120, cfg.telemetry.heartbeatIntervalSec)
        assertEquals(200, cfg.telemetry.maxOfflineQueueSize)
        assertEquals(15_000L, cfg.tuning.overlayDisplayDurationMs)
        assertEquals(0.80, cfg.tuning.maybePayRatio, 0.001)
        assertEquals("€", cfg.tuning.remoteDefaults.currencySymbol)
        assertEquals(1.8, cfg.tuning.remoteDefaults.minNetPerKm!!, 0.001)

        val boltOffer = RideOfferParser.parse(
            "com.bolt.driver",
            listOf("Bolt", "18.50 €", "0.6 km", "8.4 km", "Accepter"),
            cfg
        )
        assertNotNull(boltOffer)
        assertEquals("Bolt", boltOffer!!.platform)
        assertEquals("€", boltOffer.currencySymbol)
        assertEquals(18.50, boltOffer.fareAmount, 0.01)
    }

    @Test
    fun announcementsSupportTargetingLocalizationAndMultipleEntries() {
        val json = """
            {
              "config_version": "2.4.0",
              "announcement": {
                "enabled": true,
                "id": "global_v24",
                "severity": "info",
                "display_mode": "both",
                "title": "Welcome Beta",
                "title_hi": "बीटा में स्वागत है",
                "body": "Thanks for testing!",
                "body_hi": "टेस्ट करने के लिए धन्यवाद!"
              },
              "announcements": [
                {
                  "enabled": true,
                  "id": "update_old_apks",
                  "severity": "urgent",
                  "display_mode": "both",
                  "max_version_code": 37,
                  "title": "Update Required",
                  "body": "Install v2.4.0"
                },
                {
                  "enabled": true,
                  "id": "vip_tester",
                  "severity": "success",
                  "target_aliases": ["alex"],
                  "title": "Hey Alex",
                  "body": "Special check-in"
                }
              ]
            }
        """.trimIndent()

        val cfg = ParserConfig.fromJson(json)!!
        val oldUserAnns = cfg.activeAnnouncementsFor(versionCode = 37, alias = "bob", phone = "", lang = "hi")
        assertEquals(2, oldUserAnns.size)
        assertTrue(oldUserAnns.any { it.id == "update_old_apks" })
        val global = oldUserAnns.first { it.id == "global_v24" }
        assertEquals("बीटा में स्वागत है", global.localizedTitle("hi"))
        assertEquals("टेस्ट करने के लिए धन्यवाद!", global.localizedBody("hi"))
        assertEquals("Welcome Beta", global.localizedTitle("en"))

        val newAlexAnns = cfg.activeAnnouncementsFor(versionCode = 38, alias = "alex", phone = "", lang = "en")
        assertEquals(2, newAlexAnns.size)
        assertFalse(newAlexAnns.any { it.id == "update_old_apks" })
        assertTrue(newAlexAnns.any { it.id == "vip_tester" })
    }

    @Test
    fun diagnosesUnparsedReasonsAndPropagatesVehicleModeAndTuning() {
        val noTrigger = RideOfferParser.parseWithDiagnosis("com.ubercab.driver", listOf("Online", "Battery 88%"))
        assertNull(noTrigger.offer)
        assertEquals("no_trigger_word", noTrigger.failReason)

        val noFare = RideOfferParser.parseWithDiagnosis("com.ubercab.driver", listOf("Accept", "2.4 km"))
        assertNull(noFare.offer)
        assertEquals("no_fare_matched", noFare.failReason)

        val noDist = RideOfferParser.parseWithDiagnosis("com.ubercab.driver", listOf("Accept", "₹150"))
        assertNull(noDist.offer)
        assertEquals("no_distance_matched", noDist.failReason)

        val sig1 = RideOfferParser.normalizeForUnparsedSignature("com.ubercab.driver", listOf("Accept", "10 sec left"))
        val sig2 = RideOfferParser.normalizeForUnparsedSignature("com.ubercab.driver", listOf("Accept", "9 sec left"))
        assertEquals(sig1, sig2)

        assertEquals("motorcycle", TomTomTrafficClient.travelModeForVehicle(VehicleCategory.BIKE_SCOOTER.name))
        assertEquals("car", TomTomTrafficClient.travelModeForVehicle(VehicleCategory.CAR.name))
        assertEquals("car", TomTomTrafficClient.travelModeForVehicle(VehicleCategory.AUTO.name))

        val offer = ParsedRideOffer("Uber", 100.0, "₹", 0.5, 9.5, "Indiranagar", "Koramangala", 20)
        val hiSettings = CopilotSettings(
            currencySymbol = "₹",
            fuelCostPerKm = 1.0,
            commissionPercent = 20.0,
            minNetPerKm = 10.0,
            maxDetourKm = 2.0,
            targetDestination = "Koramangala",
            targetPoint = null,
            minNetPerHour = 100.0,
            maybePayRatio = 0.65,
            appLanguage = "hi"
        )
        val evalHi = RouteAndProfitCalculator.evaluate(offer, hiSettings, null, null)
        assertEquals(DecisionVerdict.MAYBE, evalHi.verdict)
        assertEquals("सोचें (MAYBE) · Uber", evalHi.headline)

        assertTrue(OfferDispatcher.matchesAlertFilter("ALL", DecisionVerdict.DECLINE))
        assertFalse(OfferDispatcher.matchesAlertFilter("GOOD_ONLY", DecisionVerdict.DECLINE))
        assertTrue(OfferDispatcher.matchesAlertFilter("GOOD_ONLY", DecisionVerdict.MAYBE))
        assertFalse(OfferDispatcher.matchesAlertFilter("GREEN_ONLY", DecisionVerdict.MAYBE))
        assertTrue(OfferDispatcher.matchesAlertFilter("GREEN_ONLY", DecisionVerdict.ACCEPT))
    }

    @Test
    fun parsesAppUpdateConfigAndChecksVersionAvailabilityAndSha256() {
        val json = """
            {
              "config_version": "2.4.1",
              "app_update": {
                "enabled": true,
                "latest_version_code": 39,
                "latest_version_name": "2.4.1",
                "apk_url": "https://github.com/trem0L0/ride-copilot/releases/latest/download/Tafer-Beta.apk",
                "release_notes": "Improved Rapido parsing",
                "release_notes_hi": "बेहतर Rapido पहचान",
                "force_update": true,
                "sha256": "ABCDEF0123456789"
              }
            }
        """.trimIndent()

        val cfg = ParserConfig.fromJson(json)
        assertNotNull(cfg)
        val upd = cfg!!.appUpdate
        assertTrue(upd.enabled)
        assertTrue(upd.forceUpdate)
        assertEquals(39, upd.latestVersionCode)
        assertEquals("2.4.1", upd.latestVersionName)
        assertEquals("abcdef0123456789", upd.sha256)
        assertTrue(upd.isUpdateAvailable(currentVersionCode = 38))
        assertFalse(upd.isUpdateAvailable(currentVersionCode = 39))
        assertFalse(upd.isUpdateAvailable(currentVersionCode = 40))
        assertEquals("बेहतर Rapido पहचान", upd.localizedReleaseNotes("hi"))
        assertEquals("Improved Rapido parsing", upd.localizedReleaseNotes("en"))

        val tmp = java.io.File.createTempFile("tafer_sha_test", ".bin")
        try {
            tmp.writeText("tafer-beta")
            val hash = InAppUpdateManager.computeSha256(tmp)
            assertEquals(64, hash.length)
            assertEquals(hash, InAppUpdateManager.computeSha256(tmp))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun parsesFeedbackChannelRepliesTargetingAndLocalMessageRoundTrip() {
        val json = """
            {
              "config_version": "2.4.0",
              "feedback_channel": {
                "enabled": true,
                "title": "Beta Support",
                "whatsapp_phone": "+33767259722",
                "whatsapp_prefill": "Hi, I'm testing Tafer Beta:",
                "replies": [
                  {
                    "id": "welcome_1",
                    "author": "Tafer Team",
                    "message": "Welcome!",
                    "message_hi": "स्वागत है!"
                  },
                  {
                    "id": "reply_rahul",
                    "author": "Founder",
                    "message": "Fixed your Rapido issue",
                    "target_alias": "rahul"
                  },
                  {
                    "id": "reply_phone",
                    "author": "Founder",
                    "message": "Check settings",
                    "target_phone": "9876543210"
                  }
                ]
              }
            }
        """.trimIndent()

        val cfg = ParserConfig.fromJson(json)!!
        val fb = cfg.feedbackChannel
        assertTrue(fb.enabled)
        assertEquals("Beta Support", fb.localizedTitle("en"))
        assertEquals(AppStrings.feedbackTitle("hi"), fb.localizedTitle("hi"))
        val waUrl = fb.buildWhatsAppUrl("en", "Alex", "2.4.0")
        assertTrue(waUrl.startsWith("https://wa.me/33767259722?text="))
        assertTrue(waUrl.contains("Alex"))

        val rahulReplies = fb.repliesFor(installId = "inst-1", alias = "rahul", phone = "+91 11111 22222")
        assertEquals(2, rahulReplies.size)
        assertTrue(rahulReplies.any { it.id == "reply_rahul" })
        assertFalse(rahulReplies.any { it.id == "reply_phone" })

        val phoneReplies = fb.repliesFor(installId = "inst-2", alias = "amit", phone = "+91 98765 43210")
        assertEquals(2, phoneReplies.size)
        assertTrue(phoneReplies.any { it.id == "reply_phone" })
        assertEquals("स्वागत है!", phoneReplies.first { it.id == "welcome_1" }.localizedMessage("hi"))

        val local = LocalFeedbackMessage("fb_1", 1_700_000_000_000L, "BUG", "Overlay not showing", true, delivered = true)
        val decoded = LocalFeedbackMessage.fromJson(local.toJson())
        assertNotNull(decoded)
        assertEquals("fb_1", decoded!!.id)
        assertEquals("BUG", decoded.category)
        assertEquals("Overlay not showing", decoded.body)
        assertTrue(decoded.includedLogs)
        assertTrue(decoded.delivered)
    }

    @Test
    fun parsesSwiggySingleMultiAndInstamartOrders() {
        val singleLines = listOf(
            "Reject ×",
            "Estimated Earning",
            "₹100",
            "INCLUDES",
            "₹75 Surge",
            "Time: 13 mins",
            "Distance: 3.11 kms",
            "Pickup food",
            "Shree Balaji Family Dhaba",
            "Accept order"
        )
        val single = RideOfferParser.parse("in.swiggy.deliveryapp", singleLines, ParserConfig.DEFAULT)
        assertNotNull(single)
        assertEquals("Swiggy", single!!.platform)
        assertEquals(OfferCategory.FOOD_DELIVERY, single.category)
        assertEquals(100.0, single.fareAmount, 0.01) // Surge is included, must NOT become 175
        assertEquals(3.11, single.tripKm, 0.01)
        assertEquals(13, single.durationMin)
        assertEquals("Shree Balaji Family Dhaba", single.pickupLocation)
        assertFalse(single.isBatched)

        val multiLines = listOf(
            "+ 2 pickups +",
            "2 PICKUP EARNINGS",
            "₹130",
            "31 mins • 10.16 kms",
            "2 PICKUP DETAILS",
            "LunchBox - Meals and Thalis",
            "Accept order"
        )
        val multi = RideOfferParser.parse("in.swiggy.deliveryapp", multiLines, ParserConfig.DEFAULT)
        assertNotNull(multi)
        assertEquals(130.0, multi!!.fareAmount, 0.01)
        assertEquals(10.16, multi.tripKm, 0.01)
        assertEquals(31, multi.durationMin)
        assertTrue(multi.isBatched)

        val instamartLines = listOf(
            "Instamart Order",
            "ESTIMATED EARNING",
            "₹50 - ₹50",
            "Time: 6 mins",
            "Distance: 1.05 kms",
            "Pickup order",
            "Instamart",
            "Accept order"
        )
        val insta = RideOfferParser.parse("in.swiggy.deliveryapp", instamartLines, ParserConfig.DEFAULT)
        assertNotNull(insta)
        assertEquals(OfferCategory.GROCERY, insta!!.category)
        assertEquals(50.0, insta.fareAmount, 0.01)
        assertEquals(1.05, insta.tripKm, 0.01)
    }

    @Test
    fun parsesZomatoShadowfaxAndLoadShareOrdersAccurately() {
        val zomatoLines = listOf(
            "× Deny",
            "New order!",
            "Expected earnings",
            "₹49.9",
            "Pickup: 2.66 km | Drop: 4.54 km",
            "PICK UP",
            "Fresh Box",
            "3rd Floor, Np Tower, Colony More, Kankarbagh, Patna",
            "6 mins away",
            "Accept order"
        )
        val zomato = RideOfferParser.parse("com.zomato.delivery", zomatoLines, ParserConfig.DEFAULT)
        assertNotNull(zomato)
        assertEquals("Zomato", zomato!!.platform)
        assertEquals(OfferCategory.FOOD_DELIVERY, zomato.category)
        assertEquals(49.9, zomato.fareAmount, 0.01)
        assertEquals(2.66, zomato.pickupKm, 0.01)
        assertEquals(4.54, zomato.tripKm, 0.01)
        assertNull(zomato.durationMin) // "6 mins away" is pickup ETA only, NOT total trip duration
        assertEquals(6, zomato.pickupEtaMin)
        assertEquals("Fresh Box", zomato.pickupLocation)

        val shadowfaxLines = listOf(
            "₹47",
            "Prepaid",
            "Pickup: 1.9 km",
            "High Wait Time",
            "Wazwan Legacy (Toing): Shop No 1 Below Golds gym, Mohali",
            "Drop: 4.7 km",
            "Greater Mohali",
            "Accept Order"
        )
        val sfx = RideOfferParser.parse("com.shadowfax.partner", shadowfaxLines, ParserConfig.DEFAULT)
        assertNotNull(sfx)
        assertEquals("Shadowfax", sfx!!.platform)
        assertEquals(47.0, sfx.fareAmount, 0.01)
        assertEquals(1.9, sfx.pickupKm, 0.01)
        assertEquals(4.7, sfx.tripKm, 0.01)
        assertTrue(sfx.isHighWaitTime)
        assertFalse(sfx.isCod)
        assertTrue(sfx.pickupLocation!!.contains("Wazwan Legacy"))

        val loadShareCard1 = listOf(
            "₹44 + ₹15",
            "Sinthi",
            "2.8 km",
            "MBA chaiwala (Gupta Foodeez)",
            "South Dumdum & Baguihati",
            "3.2 km",
            "Df Block",
            "Choose Order"
        )
        val loadShareCard2 = listOf(
            "₹62 + ₹15",
            "Barabazaar",
            "3.3 km",
            "Truth Bowl",
            "Salt Lake",
            "5.0 km",
            "Choose Order"
        )
        val ls = RideOfferParser.parseBestCard(
            "com.loadshare.deliveryapp",
            listOf(loadShareCard1, loadShareCard2),
            ParserConfig.DEFAULT
        )
        assertNotNull(ls)
        assertEquals("LoadShare", ls!!.platform)
        assertEquals(59.0, ls.fareAmount, 0.01) // 44 + 15 summed
        assertEquals(2.8, ls.pickupKm, 0.01)
        assertEquals(3.2, ls.tripKm, 0.01)
    }

    @Test
    fun distinguishesRapidoOwnlyDeliveryParcelAndBikeAndEvaluatesDeliveryRules() {
        val rapidoDeliveryLines = listOf(
            "Delivery",
            "₹33 + ₹7 (Rapido)",
            "3 Km",
            "Charminar Chowmahalla Palace - KFC, Punch Mohalla, Hyderabad",
            "2.3 Km",
            "Falaknuma - Quadri Chaman Road, Hyderabad",
            "Customer added ₹5 extra",
            "Accept"
        )
        val ownly = RideOfferParser.parse("com.rapido.captain", rapidoDeliveryLines, ParserConfig.DEFAULT)
        assertNotNull(ownly)
        assertEquals("Rapido", ownly!!.platform)
        assertEquals(OfferCategory.FOOD_DELIVERY, ownly.category)
        assertEquals(45.0, ownly.fareAmount, 0.01) // 33 + 7 + 5 extra
        assertEquals(3.0, ownly.pickupKm, 0.01)
        assertEquals(2.3, ownly.tripKm, 0.01)

        val rapidoBikeLines = listOf(
            "Bike",
            "₹29 (Cash)",
            "0.8 Km",
            "Indiranagar Metro, Bengaluru",
            "2.4 Km",
            "Koramangala 4th Block, Bengaluru",
            "Customer added ₹40 TIP",
            "Accept"
        )
        val bike = RideOfferParser.parse("com.rapido.captain", rapidoBikeLines, ParserConfig.DEFAULT)
        assertNotNull(bike)
        assertEquals(OfferCategory.RIDE, bike!!.category)
        assertEquals(69.0, bike.fareAmount, 0.01) // 29 + 40 TIP

        // Work mode filtering
        assertTrue(OfferDispatcher.matchesWorkMode(ConfigStore.WORK_MODE_AUTO, OfferCategory.FOOD_DELIVERY))
        assertTrue(OfferDispatcher.matchesWorkMode(ConfigStore.WORK_MODE_AUTO, OfferCategory.RIDE))
        assertTrue(OfferDispatcher.matchesWorkMode(ConfigStore.WORK_MODE_DELIVERY, OfferCategory.FOOD_DELIVERY))
        assertFalse(OfferDispatcher.matchesWorkMode(ConfigStore.WORK_MODE_DELIVERY, OfferCategory.RIDE))
        assertTrue(OfferDispatcher.matchesWorkMode(ConfigStore.WORK_MODE_RIDE, OfferCategory.RIDE))
        assertFalse(OfferDispatcher.matchesWorkMode(ConfigStore.WORK_MODE_RIDE, OfferCategory.FOOD_DELIVERY))

        // Delivery calculator: 0% commission + avgWaitMin applied + headline shows "Rapido Delivery"
        val deliverySettings = CopilotSettings(
            currencySymbol = "₹",
            fuelCostPerKm = 2.0,
            commissionPercent = 0.0,
            minNetPerKm = 6.0,
            maxDetourKm = 2.0,
            targetDestination = "",
            targetPoint = null,
            minNetPerHour = 60.0,
            maxPickupKm = 3.5,
            maxTripKm = 12.0,
            maxDurationMin = 45,
            avgWaitMin = 8
        )
        val eval = RouteAndProfitCalculator.evaluate(ownly, deliverySettings, null, null)
        assertEquals("Rapido Delivery", eval.platform)
        assertEquals(0.0, eval.commissionAmount, 0.01)
        assertTrue((eval.estimatedMinutes ?: 0) >= 15) // includes estimated drive + 8m restaurant wait
        assertEquals(DecisionVerdict.ACCEPT, eval.verdict)
    }

    @Test
    fun enforcesGoToZonesLongTripBypassBlockedZonesBoostAndPaymentFilters() {
        val baseOffer = ParsedRideOffer(
            platform = "Rapido",
            fareAmount = 260.0,
            currencySymbol = "₹",
            pickupKm = 1.0,
            tripKm = 8.0,
            pickupLocation = "Indiranagar",
            dropLocation = "Whitefield",
            isBoost = false,
            paymentMode = "CASH"
        )
        val baseSettings = CopilotSettings(
            currencySymbol = "₹",
            fuelCostPerKm = 3.5,
            commissionPercent = 20.0,
            minNetPerKm = 14.0,
            maxDetourKm = 3.0,
            targetDestination = "",
            targetPoint = null
        )

        // 1. Go-To zone mismatch declines, matching drop accepts
        val goToSettings = baseSettings.copy(goToKeywords = listOf("Koramangala", "HSR"))
        val miss = RouteAndProfitCalculator.evaluate(baseOffer, goToSettings, null, null)
        assertEquals(DecisionVerdict.DECLINE, miss.verdict)
        assertTrue(miss.filterReason!!.contains("Go-To"))

        val hit = RouteAndProfitCalculator.evaluate(
            baseOffer.copy(dropLocation = "Koramangala 4th Block"),
            goToSettings,
            null,
            null
        )
        assertEquals(DecisionVerdict.ACCEPT, hit.verdict)

        // 2. Go-To long-trip bypass allows long profitable trip in any direction
        val bypassSettings = goToSettings.copy(goToAnyAfterKm = 12.0)
        val longTrip = RouteAndProfitCalculator.evaluate(
            baseOffer.copy(fareAmount = 480.0, tripKm = 14.0, dropLocation = "Airport"),
            bypassSettings,
            null,
            null
        )
        assertEquals(DecisionVerdict.ACCEPT, longTrip.verdict)

        // 3. Blocked pickup and blocked drop zones decline
        val blockedDrop = RouteAndProfitCalculator.evaluate(
            baseOffer,
            baseSettings.copy(blockedDropWords = listOf("Whitefield")),
            null,
            null
        )
        assertEquals(DecisionVerdict.DECLINE, blockedDrop.verdict)
        assertTrue(blockedDrop.filterReason!!.contains("Blocked drop"))

        val blockedPickup = RouteAndProfitCalculator.evaluate(
            baseOffer,
            baseSettings.copy(blockedPickupWords = listOf("Indiranagar")),
            null,
            null
        )
        assertEquals(DecisionVerdict.DECLINE, blockedPickup.verdict)
        assertTrue(blockedPickup.filterReason!!.contains("Blocked pickup"))

        // 4. Boost / Saver filter & Payment mode filter & Min/Max fare
        val boostLines = listOf("Rapido Bike Saver", "₹180", "1.0 km away", "5.0 km", "Cash", "Accept")
        val boostOffer = RideOfferParser.parse("com.rapido.captain", boostLines, ParserConfig.DEFAULT)!!
        assertTrue(boostOffer.isBoost)
        assertEquals("CASH", boostOffer.paymentMode)

        val boostDeclined = RouteAndProfitCalculator.evaluate(
            boostOffer,
            baseSettings.copy(acceptBoostOffers = false),
            null,
            null
        )
        assertEquals(DecisionVerdict.DECLINE, boostDeclined.verdict)

        val onlineOnlyDeclined = RouteAndProfitCalculator.evaluate(
            boostOffer,
            baseSettings.copy(paymentFilterMode = ConfigStore.PAYMENT_FILTER_ONLINE_ONLY),
            null,
            null
        )
        assertEquals(DecisionVerdict.DECLINE, onlineOnlyDeclined.verdict)

        val minFareDeclined = RouteAndProfitCalculator.evaluate(
            baseOffer,
            baseSettings.copy(minFareAmount = 300.0),
            null,
            null
        )
        assertEquals(DecisionVerdict.DECLINE, minFareDeclined.verdict)
    }

    @Test
    fun redactsEmailsAndPhoneNumbersFromDiagnosticsAndTelemetry() {
        val raw = "Driver Ravi +91 98765 43210 email driver.test@example.com fare ₹180 4.5 km"
        val redacted = RemoteLogUploader.redactPii(raw)
        assertFalse(redacted.contains("98765"))
        assertFalse(redacted.contains("driver.test@example.com"))
        assertTrue(redacted.contains("[REDACTED_EMAIL]"))
        assertTrue(redacted.contains("[REDACTED_NUM]"))
        assertTrue(redacted.contains("₹180"))
    }

    @Test
    fun ocrFallbackSkipsIdleScreensBacksOffAndMultiCardGateSkipsSingleCard() {
        // Idle home screen (>6 lines, passive words like "Captain"/"Wallet" + earnings fare) must NOT trigger OCR
        val idleLines = listOf(
            "Rapido Captain", "You are online", "Wallet", "Today's earnings ₹520",
            "Incentives", "Help", "Profile", "Settings"
        )
        val idleDiag = RideOfferParser.parseWithDiagnosis("com.rapido.captain", idleLines, ParserConfig.DEFAULT)
        assertEquals("no_distance_matched", idleDiag.failReason)
        assertFalse(OfferOcrFallback.shouldTriggerForDiagnosis(idleLines, idleDiag))

        // Remote-added custom trigger word in parser_config.json DOES trigger OCR automatically
        val customCfg = ParserConfig.fromJson(
            """{"config_version":"2.4.1","offer_trigger_words":["स्वीकार"],"app_tuning":{"ocr_fallback_enabled":false}}"""
        )!!
        assertFalse(customCfg.tuning.ocrFallbackEnabled)
        val hindiOfferLines = listOf("Rapido", "स्वीकार", "Indiranagar", "Koramangala", "Cash", "Bike", "4.8")
        val hindiDiag = RideOfferParser.parseWithDiagnosis("com.rapido.captain", hindiOfferLines, customCfg)
        assertTrue(OfferOcrFallback.shouldTriggerForDiagnosis(hindiOfferLines, hindiDiag))

        // Sparse Canvas screen (<=6 lines) and partial offer cards with Accept DO trigger OCR
        val sparseLines = listOf("Rapido", "Online")
        val sparseDiag = RideOfferParser.parseWithDiagnosis("com.rapido.captain", sparseLines, ParserConfig.DEFAULT)
        assertTrue(OfferOcrFallback.shouldTriggerForDiagnosis(sparseLines, sparseDiag))

        val partialOfferLines = listOf(
            "Rapido Captain", "Indiranagar", "Koramangala", "Accept", "Cash", "Bike", "4.8", "Pickup"
        )
        val partialDiag = RideOfferParser.parseWithDiagnosis("com.rapido.captain", partialOfferLines, ParserConfig.DEFAULT)
        assertTrue(OfferOcrFallback.shouldTriggerForDiagnosis(partialOfferLines, partialDiag))

        // Backoff progression and cap on unchanged screens, immediate reset on new screen
        assertEquals(2_000L, OfferOcrFallback.backoffIntervalMs(0, isWindowStateChange = true))
        assertEquals(3_500L, OfferOcrFallback.backoffIntervalMs(0, isWindowStateChange = false))
        assertEquals(10_000L, OfferOcrFallback.backoffIntervalMs(1, isWindowStateChange = false))
        assertEquals(30_000L, OfferOcrFallback.backoffIntervalMs(2, isWindowStateChange = false))
        assertFalse(OfferOcrFallback.canAttemptOnScreen(sameScreen = true, misses = 3, elapsedMs = 60_000L, isWindowStateChange = false))
        assertTrue(OfferOcrFallback.canAttemptOnScreen(sameScreen = false, misses = 3, elapsedMs = 3_500L, isWindowStateChange = false))

        // Multi-card tree walk gate only triggers when 2+ action buttons are present
        assertFalse(RideOfferAccessibilityService.hasMultipleActionButtons(listOf("₹120", "3.2 km", "Accept")))
        assertTrue(RideOfferAccessibilityService.hasMultipleActionButtons(listOf("₹120", "Choose Order", "₹150", "Choose Order")))

        // Fuel price per liter -> fuel cost per km calculation
        assertEquals(2.1, VehicleCatalog.computeFuelCostPerKm(mileage = 50.0, fuelPrice = 105.0, fallback = 3.5), 0.001)
        assertEquals(3.5, VehicleCatalog.computeFuelCostPerKm(mileage = 0.0, fuelPrice = 105.0, fallback = 3.5), 0.001)
    }

    @Test
    fun enforcesAntiClockRollbackAndServerBlockOnAccessStatus() {
        val dayMs = 24L * 60L * 60L * 1000L
        val firstLaunch = 1_700_000_000_000L
        val proExp = firstLaunch + 30 * dayMs
        val billingCfg = BillingConfig.DEFAULT.copy(trialDays = 7, betaEnabled = true)

        // Device clock rolled back by 20 days cannot reopen expired Pro when server high-water mark is past expiry
        val afterRollback = BillingManager.evaluateAccessStatus(
            serverBlocked = false,
            serverBlockMessage = "",
            driverPhone = "",
            lastPaymentUtr = "TAFER-PRO-1",
            firstLaunchMs = firstLaunch,
            proExpiresAtMs = proExp,
            appliedPromoCode = "",
            maxObservedClockMs = proExp + dayMs,
            billingConfig = billingCfg,
            nowMs = firstLaunch + 10 * dayMs
        )
        assertEquals(SubscriptionState.EXPIRED, afterRollback.state)

        // Server-side block immediately forces EXPIRED with server message
        val blocked = BillingManager.evaluateAccessStatus(
            serverBlocked = true,
            serverBlockMessage = "Account suspended",
            driverPhone = "",
            lastPaymentUtr = "TAFER-PRO-1",
            firstLaunchMs = firstLaunch,
            proExpiresAtMs = proExp + 365 * dayMs,
            appliedPromoCode = "",
            maxObservedClockMs = firstLaunch + dayMs,
            billingConfig = billingCfg,
            nowMs = firstLaunch + dayMs
        )
        assertEquals(SubscriptionState.EXPIRED, blocked.state)
        assertEquals("Account suspended", blocked.label)

        // High-water mark unset (0L) uses supplied nowMs directly
        assertEquals(firstLaunch + dayMs, BillingManager.effectiveNowMs(firstLaunch + dayMs, 0L))
    }
}
