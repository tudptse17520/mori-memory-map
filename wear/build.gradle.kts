// Mori Admin for the Galaxy Watch (Wear OS 3+). A separate, sideloaded app (not published). Two sources: the real
// data in Cloud Firestore, anywhere, once a person admin links the watch with a short code (2026-11-14); or the sample
// console on the owner's laptop over the home Wi-Fi. No sensors, no memories, no messages.
import groovy.json.JsonSlurper

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The Firebase web config of the Mori Admin page (admin/.env.hosted.local, written by firebase/cli/publish-admin.mjs,
// never committed): the watch signs in with the same project. Absent: only the laptop source is offered.
val firebaseWeb: Map<String, String> = rootProject.file("admin/.env.hosted.local").takeIf { it.isFile }?.readLines()
    ?.firstOrNull { it.startsWith("VITE_FIREBASE_CONFIG=") }?.substringAfter('=')
    ?.let { @Suppress("UNCHECKED_CAST") (JsonSlurper().parseText(it) as Map<String, Any?>).mapValues { (_, v) -> v?.toString().orEmpty() } }
    ?: emptyMap()
fun quoted(v: String?) = "\"" + (v ?: "").replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.mori.admin.wear"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.mori.admin.wear"
        // Wear OS 3 (API 30) and later: every Galaxy Watch from the Watch4 on.
        minSdk = 30
        targetSdk = 36
        versionCode = 4
        versionName = "0.4.0"
        buildConfigField("String", "FIREBASE_API_KEY", quoted(firebaseWeb["apiKey"]))
        buildConfigField("String", "FIREBASE_APP_ID", quoted(firebaseWeb["appId"]))
        buildConfigField("String", "FIREBASE_PROJECT_ID", quoted(firebaseWeb["projectId"]))
        // -PmoriWearEmulator=true: the local Emulator Suite (demo-mori) at 10.0.2.2, for checks on the Wear emulator only.
        buildConfigField("boolean", "FIREBASE_EMULATOR", (providers.gradleProperty("moriWearEmulator").orNull == "true").toString())
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Sideloaded to the owner's own watch only; the SDK debug key, never the owner's release key.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    implementation(libs.androidx.compose.material.icons.core)
    // The watch keyboard (RemoteInput) for typing the laptop address and the access code.
    implementation(libs.wear.input)
    // The Mori Admin tile and the watch-face complication (open reports).
    implementation(libs.wear.tiles)
    implementation(libs.wear.protolayout)
    implementation(libs.wear.protolayout.expression)
    implementation(libs.wear.complications.data.source.ktx)
    implementation(libs.androidx.concurrent.futures.ktx)
    // Real data anywhere (owner request 2026-11-14): Firebase Authentication (anonymous, then linked by a person admin)
    // and Cloud Firestore, from the same pinned BoM as the phone app; no Analytics, Crashlytics or Messaging.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)
    testImplementation(libs.junit)
}
