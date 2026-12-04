import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // UI06: reads app/google-services.json (outside Git; the build fails without it) into generated resources such as
    // default_web_client_id. No client ID or key is written in the source.
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

// UI09 D1: the Vietmap Tilemap key comes from local.properties (outside Git) at build time; "" when absent, and the map
// then stays the labelled illustration. It ends up in the APK (a client key cannot be hidden there): see MORI_REPORT UI09.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
// `-PmoriMapKeyOverride=x` builds with a deliberately wrong key to test the map's error state (UI09 E4) without
// touching the real key.
val vietmapTilemapKey: String = (providers.gradleProperty("moriMapKeyOverride").orNull
    ?: localProperties.getProperty("VIETMAP_TILEMAP_KEY", "")).trim()

// UI17 K: the release signing key is read from keystore.properties (outside Git, owner-made) when it exists:
// storeFile, storePassword, keyAlias, keyPassword. Without it the release build still runs and stays unsigned; no
// keystore or password is ever created or written by the build.
val keystoreProperties = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
val hasReleaseKey = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !keystoreProperties.getProperty(it).isNullOrBlank() }

val playDistribution = providers.gradleProperty("moriPlayDistribution").orNull == "true"
val plusPreviewDistribution = !playDistribution && providers.gradleProperty("moriPlusPreview").orNull == "true"

android {
    namespace = "com.mori.memorymap"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.mori.memorymap"
        minSdk = 26
        targetSdk = 36
        // UI17 K: the version says which UI phase it is (owner to confirm the scheme before the first upload).
        // 0.18: Mori Admin with real data (active days, app control, device, memory counts, health, Crashlytics).
        buildConfigField("boolean", "CHAT_REMOTE_PUSH", (providers.gradleProperty("moriChatRemotePush").orNull == "true").toString())
        buildConfigField("boolean", "DIRECT_UPDATES", "false")
        buildConfigField("boolean", "MORI_PLUS_PREVIEW", "false")
        versionCode = 87
        versionName = "0.19.68"
        // Crashlytics sends crash reports from release builds only (debug and checks keep them on the device).
        manifestPlaceholders["crashlyticsEnabled"] = "true"
        buildConfigField("String", "VIETMAP_TILEMAP_KEY",
            "\"" + vietmapTilemapKey.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // UI17 K (owner decision): R8 code shrinking/obfuscation and resource shrinking for release; the libraries'
        // own consumer rules (Firebase, Firestore, MapLibre, CameraX, Credential Manager) plus proguard-rules.pro.
        getByName("release") {
            buildConfigField("boolean", "DIRECT_UPDATES", (!playDistribution).toString())
            buildConfigField("boolean", "MORI_PLUS_PREVIEW", plusPreviewDistribution.toString())
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
        }
        // UI11 B (owner-approved): a release-like build for performance measurement only. It copies release (UI17 K: so
        // it runs the R8-shrunk code exactly as release does), is not debuggable, is profileable from the shell
        // (src/profile/AndroidManifest.xml) and is signed with the Android SDK debug key, never the owner's release
        // key. Same applicationId: the same debug certificate updates the debug install and keeps its data, and the
        // Firebase config has no client for a suffixed id. Release itself is unchanged; this type is not published.
        create("profile") {
            initWith(getByName("release"))
            buildConfigField("boolean", "DIRECT_UPDATES", "false")
            isDebuggable = false
            manifestPlaceholders["crashlyticsEnabled"] = "false"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
        // UI20 9 (check-only, owner-approved): debug's emulator switches and QA host, shrunk by R8 with release's own
        // rules, so an R8-only failure shows up in the isolated smoke run. Never assembled for publishing.
        getByName("debug") {
            manifestPlaceholders["crashlyticsEnabled"] = "false"
            // Owner 2026-11-18: the debug build says so ("Mori debug", version x.y.z-debug) so the main build on the
            // phone is never mistaken for it.
            versionNameSuffix = "-debug"
        }
        create("r8Check") {
            initWith(getByName("debug"))
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            matchingFallbacks += listOf("debug")
        }
    }
    sourceSets {
        if (!playDistribution) getByName("release").manifest.srcFile("src/direct/AndroidManifest.xml")
        getByName("r8Check") {
            kotlin.directories.add("src/debug/kotlin")
            res.directories.add("src/debug/res")
            manifest.srcFile("src/debug/AndroidManifest.xml")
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
    // UI20 7: installs src/main/baseline-prof.txt at install time, so cold start and first frames run compiled code.
    implementation(libs.androidx.profileinstaller)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    // UI04 Capture B.2 (owner-approved): live preview and still capture, pinned in libs.versions.toml.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.window)
    // Video memories (owner approval 2026-11-09: microphone + Media3, Apache-2.0).
    implementation(libs.androidx.camera.video)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui.compose)
    // Reactions (owner request 2026-11-12): the full Unicode emoji set with categories, skin tones, recents (Apache-2.0).
    // UI06 (owner-approved): Firebase Authentication and Credential Manager for Google Sign-In; UI16 (owner-approved):
    // Cloud Firestore, same BoM; 0.18 adds Crashlytics (release only) and Messaging (topics); no Analytics, Storage or
    // App Check. Versions pinned in libs.versions.toml.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.crashlytics)
    // Push notices from Mori Admin (owner request 2026-11-15), topics only.
    implementation(libs.firebase.messaging)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.kotlinx.coroutines.play.services)
    // UI09 (owner-approved, one map library): MapLibre Native draws the Vietmap vector style (UI09 C); pinned in
    // libs.versions.toml.
    implementation(libs.maplibre.android)
    implementation(libs.zxing.core)
    implementation(libs.reorderable)
    // Mori+ 3D world (owner-approved 2026-11-13): Filament renders the world and the CC0 people (glTF via gltfio).
    implementation(libs.filament.android)
    implementation(libs.filament.gltfio)
    constraints {
        implementation(libs.guava) { because("UI20 S5: GHSA-xxph-c9ww-hj94 is fixed in 33.7.2") }
    }
    testImplementation(libs.junit)
}

// A tester APK is a sideloaded artifact. A Play bundle can never contain the tester switch.
tasks.matching { it.name == "bundleRelease" }.configureEach {
    doFirst {
        check(!plusPreviewDistribution) { "Use -PmoriPlayDistribution=true for a Play bundle." }
    }
}
