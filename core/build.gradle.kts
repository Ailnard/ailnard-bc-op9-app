// Reines Kotlin ohne Android: Datenmodell, Berechnungen, Parser, Training, Navigation.
// Alles hier lässt sich ohne Handy mit ./gradlew :core:test prüfen.
plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // Nur zum Zurücklesen der eigenen FIT-Dateien im Test, nicht in der APK (Lizenz, siehe docs/entscheidungen.md).
    testImplementation("com.garmin:fit:21.223.0")
}
