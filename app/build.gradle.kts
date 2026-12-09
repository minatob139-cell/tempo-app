plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("app.cash.paparazzi")
}

android {
    namespace = "com.tempo.planner"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tempo.planner"
        minSdk = 26
        targetSdk = 35
        versionCode = 16
        versionName = "0.10.0"
    }

    // Optional fixed signing key, supplied by CI from GitHub secrets (never stored in the repo).
    val ks = rootProject.file("keystore/tempo.jks")
    val hasKey = ks.exists() && !System.getenv("TEMPO_KEY_PASSWORD").isNullOrEmpty()
    // The release workflow sets TEMPO_REQUIRE_RELEASE_KEY: a published APK must never fall back to the debug key.
    if (System.getenv("TEMPO_REQUIRE_RELEASE_KEY") == "1" && !hasKey) {
        throw GradleException("Release signing key missing (keystore/tempo.jks + TEMPO_KEY_PASSWORD). Refusing to sign with the debug key.")
    }
    signingConfigs {
        if (hasKey) create("tempo") {
            storeFile = ks
            storePassword = System.getenv("TEMPO_KEY_PASSWORD")
            keyAlias = "tempo"
            keyPassword = System.getenv("TEMPO_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (hasKey) "tempo" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // Fingerprint / face / screen-lock prompt (app lock)
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    // Android Auto car screen (templates only; idle unless the phone is connected to a car)
    implementation("androidx.car.app:app:1.7.0")
    // Place reminders: the phone's own geofencing (on-device, free, no account)
    implementation("com.google.android.gms:play-services-location:21.3.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    // Real JSON library for unit tests (Android's own is only available on the phone)
    testImplementation("org.json:json:20240303")
}

// Layout screenshots (Paparazzi) run only when asked: ./gradlew testDebugUnitTest -PlayoutShots
// The PR check asks for them; the release build skips them.
tasks.withType<Test>().configureEach {
    maxHeapSize = "3g"
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    if (!project.hasProperty("layoutShots")) exclude("**/LayoutSnapshots*")
}
