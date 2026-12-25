import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("io.sentry.android.gradle")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

val defaultApiBaseUrl = (System.getenv("TAFER_API_BASE_URL")
    ?: (findProperty("tafer.apiBaseUrl") as? String)
    ?: "https://tafer-api.andeol-lestienne.workers.dev").trim().trimEnd('/')

val autoRemoteConfigUrl = "$defaultApiBaseUrl/v1/config"

val defaultLogWebhook = (System.getenv("TAFER_LOG_WEBHOOK")
    ?: (findProperty("tafer.logWebhook") as? String)
    ?: "$defaultApiBaseUrl/v1/telemetry").trim()

val defaultTomTomKey = (System.getenv("TAFER_TOMTOM_API_KEY")
    ?: (findProperty("tafer.tomtomApiKey") as? String)
    ?: "").trim()

val defaultAppApiKey = (System.getenv("TAFER_APP_API_KEY")
    ?: (findProperty("tafer.appApiKey") as? String)
    ?: localProps.getProperty("tafer.appApiKey")
    ?: "").trim()

val defaultSentryDsn = (System.getenv("TAFER_SENTRY_DSN")
    ?: (findProperty("tafer.sentryDsn") as? String)
    ?: localProps.getProperty("tafer.sentryDsn")
    ?: "").trim()

val releaseKeystorePath = (System.getenv("TAFER_KEYSTORE_PATH")
    ?: (findProperty("tafer.keystorePath") as? String)
    ?: "").trim()
val releaseKeystoreFile = if (releaseKeystorePath.isNotBlank()) file(releaseKeystorePath) else null
val releaseKeystorePassword = (System.getenv("TAFER_KEYSTORE_PASSWORD")
    ?: (findProperty("tafer.keystorePassword") as? String)
    ?: "").trim()
val releaseKeyAlias = (System.getenv("TAFER_KEY_ALIAS")
    ?: (findProperty("tafer.keyAlias") as? String)
    ?: "").trim()
val releaseKeyPassword = (System.getenv("TAFER_KEY_PASSWORD")
    ?: (findProperty("tafer.keyPassword") as? String)
    ?: "").trim()

val hasReleaseSigning = releaseKeystoreFile != null &&
    releaseKeystoreFile.exists() &&
    releaseKeystorePassword.isNotBlank() &&
    releaseKeyAlias.isNotBlank() &&
    releaseKeyPassword.isNotBlank()

android {
    namespace = "com.ridecopilot"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.tafer"
        minSdk = 26
        targetSdk = 35
        versionCode = 38
        versionName = "2.4.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        buildConfigField("String", "DEFAULT_API_BASE_URL", "\"$defaultApiBaseUrl\"")
        buildConfigField("String", "DEFAULT_APP_API_KEY", "\"$defaultAppApiKey\"")
        buildConfigField("String", "DEFAULT_LOG_WEBHOOK", "\"$defaultLogWebhook\"")
        buildConfigField("String", "DEFAULT_REMOTE_CONFIG_URL", "\"$autoRemoteConfigUrl\"")
        buildConfigField("String", "DEFAULT_TOMTOM_API_KEY", "\"$defaultTomTomKey\"")
        buildConfigField("String", "SENTRY_DSN", "\"$defaultSentryDsn\"")
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("direct") {
            dimension = "distribution"
            buildConfigField("boolean", "ALLOW_SELF_UPDATE", "true")
            buildConfigField("String", "DISTRIBUTION_CHANNEL", "\"direct\"")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "ALLOW_SELF_UPDATE", "false")
            buildConfigField("String", "DISTRIBUTION_CHANNEL", "\"play\"")
        }
    }

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = releaseKeystoreFile
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += listOf(
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.kotlin_module",
                "DebugProbesKt.bin"
            )
        }
    }

    bundle {
        language { enableSplit = true }
        density { enableSplit = true }
        abi { enableSplit = true }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

sentry {
    autoInstallation {
        enabled.set(false)
    }
    tracingInstrumentation {
        enabled.set(false)
    }
    val hasSentryToken = System.getenv("SENTRY_AUTH_TOKEN")?.isNotBlank() == true
    includeProguardMapping.set(hasSentryToken)
    autoUploadProguardMapping.set(hasSentryToken)
    org.set(System.getenv("SENTRY_ORG") ?: "")
    projectName.set(System.getenv("SENTRY_PROJECT") ?: "")
    authToken.set(System.getenv("SENTRY_AUTH_TOKEN") ?: "")
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    implementation("io.sentry:sentry-android-core:7.22.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
