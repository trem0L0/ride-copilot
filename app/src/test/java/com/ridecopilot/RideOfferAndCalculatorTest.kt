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
}
