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

android {
    namespace = "com.ridecopilot"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.trem0l0.ridecopilot"
        minSdk = 26
        targetSdk = 35
        versionCode = 37
        versionName = "2.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "DEFAULT_LOG_WEBHOOK", "\"https://webhook.site/8f9cb1ea-e463-4851-9232-6e2b76fe6c31\"")
        buildConfigField("String", "DEFAULT_REMOTE_CONFIG_URL", "\"$autoRemoteConfigUrl\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
