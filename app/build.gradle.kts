import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Cloud backup is opt-in: drop a Firebase google-services.json into app/ to build it in.
// Without it the APK has no INTERNET permission and no Firebase code at all.
val cloudSyncEnabled = file("google-services.json").exists()
if (cloudSyncEnabled) apply(plugin = "com.google.gms.google-services")

// Web OAuth client (client_type 3) from google-services.json. Credential Manager needs this as the
// server client ID; it is a fallback in case default_web_client_id is not generated.
val webClientId: String = if (!cloudSyncEnabled) "" else runCatching {
    @Suppress("UNCHECKED_CAST")
    val json = groovy.json.JsonSlurper().parse(file("google-services.json")) as Map<String, Any?>
    val clients = json["client"] as List<Map<String, Any?>>
    clients.flatMap { (it["oauth_client"] as? List<Map<String, Any?>>).orEmpty() }
        .firstOrNull { (it["client_type"] as? Number)?.toInt() == 3 }?.get("client_id") as? String
}.getOrNull() ?: ""

// Values that don't belong in the repository: environment variable, -P property or local.properties, in that order.
val localProps = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }
fun config(name: String): String = System.getenv(name) ?: findProperty(name) as String? ?: localProps.getProperty(name) ?: ""

// Google's public sample ids: they only ever serve test ads (developers.google.com/admob/android/test-ads).
val testAdMobApp = "ca-app-pub-3940256099942544~3347511713"

android {
    namespace = "com.mrchess.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mrchess.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 32
        versionName = "1.21.1"
        buildConfigField("boolean", "CLOUD_SYNC", cloudSyncEnabled.toString())
        buildConfigField("String", "WEB_CLIENT_ID", "\"$webClientId\"")
        // Sent in the User-Agent of Chess.com and Lichess imports, so the sites can reach the maker of the app.
        buildConfigField("String", "API_CONTACT", "\"${config("MRCHESS_API_CONTACT").ifEmpty { "https://play.google.com/store/apps/details?id=com.mrchess.app" }}\"")
        // Stockfish is built for arm64 only (see scripts/build_stockfish_android.sh).
        // -Pmrchess.abi=x86_64 makes a build for emulators, with an engine for that processor in jniLibs/x86_64.
        ndk { abiFilters += (findProperty("mrchess.abi") as String?) ?: "arm64-v8a" }
    }

    signingConfigs {
        // Fixed key so every CI build installs as an update over the previous one.
        // It is committed for easy sideloading; set MRCHESS_KEYSTORE* env vars to use a private key.
        create("sideload") {
            storeFile = file(System.getenv("MRCHESS_KEYSTORE") ?: "mrchess-sideload.keystore")
            storePassword = System.getenv("MRCHESS_KEYSTORE_PASSWORD") ?: "mrchess-sideload"
            keyAlias = System.getenv("MRCHESS_KEY_ALIAS") ?: "mrchess"
            keyPassword = System.getenv("MRCHESS_KEY_PASSWORD") ?: "mrchess-sideload"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("sideload")
            // Always Google's test ads, whatever is configured: live ids must never be used while testing.
            manifestPlaceholders["admobAppId"] = testAdMobApp
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
        }
        release {
            // Without your own ids the release shows no ads (the SDK still needs a valid app id to start).
            manifestPlaceholders["admobAppId"] = config("MRCHESS_ADMOB_APP_ID").ifEmpty { testAdMobApp }
            buildConfigField("String", "ADMOB_BANNER_ID", "\"${config("MRCHESS_ADMOB_BANNER_ID")}\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"${config("MRCHESS_ADMOB_INTERSTITIAL_ID")}\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("sideload")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true; buildConfig = true }

    packaging {
        // The engine and the voice run as separate processes, so their "libs" must be extracted to nativeLibraryDir.
        jniLibs { useLegacyPackaging = true }
    }

    androidResources { noCompress += "tflite" }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // One process per test class, like a real app start: AndroidX's view-model factory, DataStore and
        // the engine are process-wide singletons that would otherwise keep the previous test's Application.
        unitTests.all { it.setForkEvery(1); it.maxParallelForks = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 3) }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

composeCompiler {
    @Suppress("DEPRECATION")
    stabilityConfigurationFile.set(rootProject.layout.projectDirectory.file("compose-stability.conf"))
}

dependencies {
    implementation(project(":chesscore"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.tensorflow.lite)
    implementation(libs.opencv)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    if (cloudSyncEnabled) implementation(project(":cloudsync"))
    implementation(libs.play.billing)
    implementation(libs.play.services.ads)
    implementation(libs.ump)
    // bzip2, for the coach voices the player downloads (VoiceStore).
    implementation(libs.commons.compress)
    // JVM tests of the real activity, board sessions and board gestures (Robolectric, test-only).
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

// Fail early with a helpful message if the engine binary has not been built yet.
val checkStockfish by tasks.registering {
    val lib = File(projectDir, "src/main/jniLibs/arm64-v8a/libstockfish.so")
    doLast {
        if (!lib.exists()) throw GradleException(
            "Missing ${lib.path}. Run scripts/build_stockfish_android.sh first (needs the Android NDK)."
        )
    }
}
tasks.named("preBuild") { dependsOn(checkStockfish) }
