plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val ghRepo = System.getenv("GITHUB_REPOSITORY") ?: ""
val ghBranch = System.getenv("GITHUB_REF_NAME") ?: "main"
val autoRemoteConfigUrl = if (ghRepo.isNotBlank()) {
    "https://raw.githubusercontent.com/$ghRepo/$ghBranch/parser_config.json"
} else {
    "https://raw.githubusercontent.com/trem0L0/ride-copilot/main/parser_config.json"
}

val defaultLogWebhook = (System.getenv("TAFER_LOG_WEBHOOK")
    ?: (findProperty("tafer.logWebhook") as? String)
    ?: "https://webhook.site/8f9cb1ea-e463-4851-9232-6e2b76fe6c31").trim()

val defaultTomTomKey = (System.getenv("TAFER_TOMTOM_API_KEY")
    ?: (findProperty("tafer.tomtomApiKey") as? String)
    ?: "vwgBVs1W4aTUIEg5MhpkzcHYdMh4X4E9").trim()

val betaKeystoreFile = file(
    System.getenv("TAFER_KEYSTORE_PATH")
        ?: (findProperty("tafer.keystorePath") as? String)
        ?: "keystore/tafer-beta.jks"
)
val betaKeystorePassword = System.getenv("TAFER_KEYSTORE_PASSWORD")
    ?: (findProperty("tafer.keystorePassword") as? String)
    ?: "taferbeta2026"
val betaKeyAlias = System.getenv("TAFER_KEY_ALIAS")
    ?: (findProperty("tafer.keyAlias") as? String)
    ?: "tafer_beta"
val betaKeyPassword = System.getenv("TAFER_KEY_PASSWORD")
    ?: (findProperty("tafer.keyPassword") as? String)
    ?: "taferbeta2026"

android {
    namespace = "com.ridecopilot"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.trem0l0.ridecopilot"
        minSdk = 26
        targetSdk = 35
        versionCode = 38
        versionName = "2.4.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "DEFAULT_LOG_WEBHOOK", "\"$defaultLogWebhook\"")
        buildConfigField("String", "DEFAULT_REMOTE_CONFIG_URL", "\"$autoRemoteConfigUrl\"")
        buildConfigField("String", "DEFAULT_TOMTOM_API_KEY", "\"$defaultTomTomKey\"")
    }

    signingConfigs {
        create("beta") {
            if (betaKeystoreFile.exists()) {
                storeFile = betaKeystoreFile
                storePassword = betaKeystorePassword
                keyAlias = betaKeyAlias
                keyPassword = betaKeyPassword
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            if (betaKeystoreFile.exists()) {
                signingConfig = signingConfigs.getByName("beta")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (betaKeystoreFile.exists()) {
                signingConfig = signingConfigs.getByName("beta")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
