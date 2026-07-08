import java.util.Properties

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}

plugins {
    id("petu.android.application")
    id("petu.compose")
    id("petu.hilt")
    id("petu.room")
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.compose.screenshot)
}

android {
    namespace = "com.example.petu"

    experimentalProperties["android.experimental.enableScreenshotTest"] = true

    defaultConfig {
        applicationId = "com.example.nutritrack"
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Expose the API key as a BuildConfig field
        buildConfigField(
            "String",
            "GEMINI_API_KEY",
            "\"${localProperties.getProperty("GEMINI_API_KEY") ?: ""}\""
        )
        buildConfigField(
            "String",
            "OPENAI_API_KEY",
            "\"${localProperties.getProperty("OPENAI_API_KEY") ?: ""}\""
        )
        buildConfigField(
            "String",
            "FITBIT_CLIENT_ID",
            "\"${localProperties.getProperty("FITBIT_CLIENT_ID") ?: ""}\""
        )
        buildConfigField(
            "String",
            "FITBIT_CLIENT_SECRET",
            "\"${localProperties.getProperty("FITBIT_CLIENT_SECRET") ?: ""}\""
        )
        buildConfigField(
            "String",
            "FITBIT_OAUTH_2_0_AUTH_URI",
            "\"${localProperties.getProperty("FITBIT_OAUTH_2_0_AUTH_URI") ?: ""}\""
        )
        buildConfigField(
            "String",
            "FITBIT_OAUTH_2_0_ACCESS_REFRESH_TOKEN_URI",
            "\"${localProperties.getProperty("FITBIT_OAUTH_2_0_ACCESS_REFRESH_TOKEN_URI") ?: ""}\""
        )
        buildConfigField(
            "String",
            "FITBIT_API_URL",
            "\"${localProperties.getProperty("FITBIT_API_URL") ?: ""}\""
        )
    }

    signingConfigs {
        // Fixed debug keystore committed to the repo so every machine (CI
        // runners included) signs debug builds with the same key. Without
        // this, each ephemeral CI runner generates a fresh debug keystore,
        // giving every published APK a different signature - forcing an
        // uninstall (and data wipe) before each sideloaded update.
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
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

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)
    "screenshotTestImplementation"(libs.androidx.ui.tooling)

    // CameraX
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // Image loading / permissions
    implementation(libs.coil.compose)
    implementation(libs.accompanist.permissions)

    // Hilt Compose navigation integration (hilt-android/compiler come from petu.hilt)
    implementation(libs.androidx.hilt.navigation.compose)

    // Ktor for networking
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)

    implementation(libs.androidx.datastore.preferences)
//    implementation("com.google.mediapipe:tasks-genai:0.10.24")
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.browser)
    implementation(libs.androidx.security.crypto)
}
