import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val local = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }

android {
    namespace = "in.dikhao.app"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    defaultConfig {
        applicationId = "in.dikhao.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.3"
        // The AI server: from local.properties, else the hosted one in gradle.properties, else this computer as seen from the emulator.
        buildConfigField("String", "SERVER", "\"${local.getProperty("dikhao.server") ?: providers.gradleProperty("dikhao.server").orNull?.takeIf { it.isNotBlank() } ?: "http://10.0.2.2:3000"}\"")
    }
    // A physical phone reaches the Mac via adb reverse, without exposing a LAN port.
    if (providers.gradleProperty("dikhao.usb").orNull == "true") {
        buildTypes.getByName("debug") {
            buildConfigField("String", "SERVER", "\"http://127.0.0.1:3000\"")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.05.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.12.4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
