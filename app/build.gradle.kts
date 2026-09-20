import java.util.Properties

// AI provider keys are baked into the build at compile time (see local.properties.example
// and .github/workflows/android-ci.yml) - the app has no "bring your own key" UI, so this
// is the only source. Not read from the environment directly so a plain
// `./gradlew assembleDebug` on a developer machine still works from local.properties alone.
val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}

plugins {
    id("petu.android.application")
    id("petu.compose")
    id("petu.hilt")
    alias(libs.plugins.kotlinx.serialization)
}

extensions.configure<com.android.build.api.dsl.ApplicationExtension> {
    namespace = "com.example.petu"

    defaultConfig {
        applicationId = "com.srikrishna.petu"
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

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

        create("release") {
            val keystorePath = System.getenv("KEYSTORE_FILE") ?: "release.keystore"
            val keystoreFile = rootProject.file(keystorePath)
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            // Reuses the debug keystore above (see its comment) rather than a
            // separate release identity - this app is sideloaded directly, not
            // published to Play, so there's no distinct release-signing identity
            // to manage yet, and reusing the key keeps install/update continuity
            // if a release build is ever distributed.
            val releaseSigningConfig = signingConfigs.getByName("release")
            if (releaseSigningConfig.storeFile != null) {
                signingConfig = releaseSigningConfig
            }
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
    implementation(project(":core:datastore"))
    implementation(project(":core:security"))
    implementation(project(":core:ai"))
    implementation(project(":core:miniapp"))
    implementation(project(":core:backup"))
    implementation(project(":core:integrations:fitbit"))
    implementation(project(":feature:nutrition"))
    implementation(project(":feature:todo"))
    implementation(project(":feature:notes"))
    implementation(project(":feature:period"))
    implementation(project(":feature:finance"))
    implementation(project(":feature:investments"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)

    // Hilt Compose navigation integration (hilt-android/compiler come from petu.hilt)
    implementation(libs.androidx.hilt.navigation.compose)

    // WorkManager (HiltWorkerFactory wiring for :core:backup's AutoBackupWorker and
    // :core:ai's future ModelManager download worker - see P8 in PROGRESS.md)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)

    implementation(libs.androidx.compose.material.icons.extended)
}
