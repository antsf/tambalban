import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(keystorePropertiesFile.inputStream())
}

val localPropertiesFile = rootProject.file("local.properties")
val localProperties = Properties()
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}

fun configOrNull(name: String): String? =
    (localProperties.getProperty(name) ?: System.getenv(name))?.trim()?.takeIf { it.isNotEmpty() }

fun config(name: String, default: String): String = configOrNull(name) ?: default

// A release must never ship with the placeholder backend or test ads.
gradle.taskGraph.whenReady {
    if (allTasks.any { it.project == project && it.name in setOf("assembleRelease", "bundleRelease", "packageRelease") }) {
        val missing = listOf(
            "TAMBALBAN_API_URL",
            "ADMOB_APP_ID", "ADMOB_BANNER_AD_UNIT", "ADMOB_NATIVE_AD_UNIT"
        ).filter { configOrNull(it) == null }
        if (missing.isNotEmpty()) {
            throw GradleException("Release build needs these in local.properties or the environment: $missing")
        }
    }
}

android {
    namespace = "com.tambal_ban"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tambal_ban"
        minSdk = 24
        targetSdk = 36
        versionCode = 11
        versionName = "2.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // No trailing slash. Points at a tambalban-web deployment (github.com/antsf/tambalban-web).
        buildConfigField("String", "TAMBALBAN_API_URL", "\"${config("TAMBALBAN_API_URL", "https://example.invalid")}\"")

        // Defaults are Google's public AdMob test IDs.
        buildConfigField("String", "ADMOB_BANNER_AD_UNIT", "\"${config("ADMOB_BANNER_AD_UNIT", "ca-app-pub-3940256099942544/6300978111")}\"")
        buildConfigField("String", "ADMOB_NATIVE_AD_UNIT", "\"${config("ADMOB_NATIVE_AD_UNIT", "ca-app-pub-3940256099942544/2247696110")}\"")
        manifestPlaceholders["admobAppId"] = config("ADMOB_APP_ID", "ca-app-pub-3940256099942544~3347511713")
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("tambal_ban.jks")
            storePassword = keystoreProperties.getProperty("storePassword") ?: ""
            keyAlias = keystoreProperties.getProperty("keyAlias") ?: ""
            keyPassword = keystoreProperties.getProperty("keyPassword") ?: ""
        }
    }

    buildTypes {
        debug {
            // Always Google's test ads: tapping real ones while developing breaks AdMob policy
            buildConfigField("String", "ADMOB_BANNER_AD_UNIT", "\"ca-app-pub-3940256099942544/6300978111\"")
            buildConfigField("String", "ADMOB_NATIVE_AD_UNIT", "\"ca-app-pub-3940256099942544/2247696110\"")
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    // AndroidX Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.preference.ktx)
    implementation(libs.androidx.recyclerview)

    // Lifecycle
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.lifecycle.livedata.ktx)
    implementation(libs.lifecycle.runtime.ktx)

    // OSMDroid
    implementation(libs.osmdroid.android)
    implementation(libs.osmbonuspack)

    // Google Play Services
    implementation(libs.play.services.location)
    implementation(libs.play.services.ads)

    // Play In-App Update
    implementation(libs.app.update.ktx)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics.ktx)
    implementation(libs.firebase.crashlytics.ktx)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization.converter)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)

    // Serialization
    implementation(libs.kotlinx.serialization.json)

    // Security
    implementation(libs.security.crypto)

    // UI Effects
    implementation(libs.shimmer)

    // Image Loading
    implementation(libs.coil)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.androidx.arch.core.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.espresso.intents)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.runner)
}
