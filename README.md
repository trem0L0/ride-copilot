# Tafer v2.3.0 (Ride Copilot)

Android read-only profit & Google Maps route copilot for rideshare drivers (Uber, Rapido, Ola, Grab, inDrive, Namma Yatri).

## What's Inside
- **Native Android project at repo root** (`app/`, `build.gradle.kts`, `settings.gradle.kts`) — no more zip extraction in CI.
- **GitHub Actions CI** (`.github/workflows/build-apk.yml`) runs `gradle testDebugUnitTest assembleDebug` and uploads `Tafer-APK`.
- **Interactive Web Preview** (`preview/index.html`) — open directly in any browser to test onboarding, dashboard, settings, live profit calculator, promo codes, sound chimes, floating overlay banner, and raw offer parser.
- **Remote Config** (`parser_config.json` v2.3.0): `https://raw.githubusercontent.com/trem0L0/ride-copilot/main/parser_config.json`.

## Key Features
- **Instant Green / Orange / Red overlay card** with net profit, net/km, net/hr, route reason, and 12s countdown timer.
- **3-level alert & chime filtering**: All / Green + Orange / Green Only (sounds now strictly respect the filter).
- **11 supported languages**: English, Français, Hindi, Bengali, Marathi, Telugu, Tamil, Kannada, Malayalam, Gujarati, Punjabi.
- **34 Indian vehicle presets** across Bike/Scooter, Car/Cab, and Auto (Petrol, CNG, Diesel, EV).
- **Two-stage TomTom live traffic check** for Green offers (from Google Maps destination to next ride pickup).
- **100% read-only** — reads notifications and offer screens, never auto-clicks or accepts rides.
