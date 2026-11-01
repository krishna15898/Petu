import java.util.Properties

// AI provider keys are intentionally still baked into owner-produced builds for now
// (explicit owner decision during the 2026-09 repo audit). Settings > AI Provider Keys
// can override them per device. Keep this decision separate from unrelated hardening.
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
        // One monotonically increasing Android version code for every CI-produced
        // candidate. The promoted APK is byte-for-byte this PR candidate apart from
        // signing, so it retains the code that was actually tested.
        versionCode = 1
        versionName = "0.1.0-dev"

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
        buildConfigField(
            "String",
            "CLAUDE_API_KEY",
            "\"${localProperties.getProperty("CLAUDE_API_KEY") ?: ""}\""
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
            // Release signing is supplied only by the post-merge/direct-main CI
            // publication path. PR release candidates intentionally remain unsigned.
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

    lint {
        // Lint runs explicitly through lintLocal in local and hosted verification.
        // Keep release assembly separate from the all-module lint gate.
        checkReleaseBuilds = false
    }
    testOptions.unitTests.isIncludeAndroidResources = true
}

// Variant output providers feed both the APK manifest and generated BuildConfig.
// Read changing CI metadata at task execution, so it does not invalidate the
// configuration model on every workflow run. Version task inputs still change.
val ciRunNumber = providers.environmentVariable("GITHUB_RUN_NUMBER")
val ciVersionCode = providers.environmentVariable("PETU_VERSION_CODE")
    .orElse(ciRunNumber).map { it.toInt() }.orElse(1)
val ciVersionName = providers.environmentVariable("PETU_VERSION_NAME")
    .orElse(ciRunNumber.map { "0.1.0-build.${it.toIntOrNull() ?: 1}" })
    .orElse("0.1.0-dev")
extensions.configure<com.android.build.api.variant.ApplicationAndroidComponentsExtension> {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            output.versionCode.set(ciVersionCode)
            output.versionName.set(ciVersionName)
        }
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
    implementation(project(":core:sharing"))
    implementation(project(":core:integrations:fitbit"))
    implementation(project(":feature:nutrition"))
    implementation(project(":feature:period"))
    implementation(project(":feature:finance"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    androidTestImplementation(libs.androidx.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.work.testing)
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
