plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// CI sets GITHUB_RUN_NUMBER, so every build on main gets a higher versionCode.
// That is what lets Android install a new APK over the old one.
val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

// Release signing comes from environment variables set by the CI workflow
// (from the GitHub secrets SIGNING_KEYSTORE_BASE64 and SIGNING_PASSWORD).
val signingStoreFile = System.getenv("SIGNING_STORE_FILE")
val signingPassword = System.getenv("SIGNING_PASSWORD")

android {
    namespace = "io.github.ailnard.bikecomputer"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.ailnard.bikecomputer"
        minSdk = 31
        targetSdk = 36
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
        // Native Bibliotheken (MapLibre) nur fürs Handy (arm64) und den Emulator (x86_64).
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    signingConfigs {
        if (signingStoreFile != null && signingPassword != null) {
            create("release") {
                storeFile = file(signingStoreFile)
                storePassword = signingPassword
                keyAlias = "op9app"
                keyPassword = signingPassword
            }
        }
    }

    // github: sideload build with its own OTA updater (GitHub Releases).
    // play:   Google Play build; Play delivers updates, so no self-update code
    //         and no install permissions (required by Play policy).
    flavorDimensions += "store"
    productFlavors {
        create("github") { dimension = "store" }
        create("play") { dimension = "store" }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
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
        compose = true
        buildConfig = true
        // Dienst-Schnittstelle der BRouter-App (AP13).
        aidl = true
    }
}

dependencies {
    implementation(project(":core"))
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    // Offline-Vektorkarte aus PMTiles (AP08, Lastenheft Kapitel 5)
    implementation("org.maplibre.gl:android-sdk:13.8.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
