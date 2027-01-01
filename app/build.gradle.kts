import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

plugins {
    id("petu.android.application")
    id("petu.compose")
    id("petu.hilt")
    alias(libs.plugins.kotlinx.serialization)
}

@CacheableTask
abstract class PackagePetuLicense : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val sourceLicense: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun packageLicense() {
        sourceLicense.get().asFile.copyTo(
            outputDirectory.file("legal/petu_license.txt").get().asFile,
            overwrite = true,
        )
    }
}

val packagePetuLicense = tasks.register<PackagePetuLicense>("packagePetuLicense") {
    sourceLicense.set(rootProject.layout.projectDirectory.file("LICENSE"))
    outputDirectory.set(layout.buildDirectory.dir("generated/petu-license/assets"))
}

extensions.configure<com.android.build.api.dsl.ApplicationExtension> {
    namespace = "com.mrperfectlyfine.petu"

    defaultConfig {
        applicationId = "com.mrperfectlyfine.petu"
        manifestPlaceholders["petuLinkScheme"] = "petu"
        // One monotonically increasing Android version code for every CI-produced
        // candidate. The promoted APK is byte-for-byte this PR candidate apart from
        // signing, so it retains the code that was actually tested.
        versionCode = 1
        versionName = "0.1.0-dev"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

        create("dev") {
            initWith(getByName("release"))
            // Keep the existing testing app identity so Petu Dev updates it in place.
            applicationIdSuffix = ".preview"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            manifestPlaceholders["petuLinkScheme"] = "petu-preview"
        }
    }

    buildFeatures {
        buildConfig = true
    }

    lint {
        // Lint runs explicitly through lintLocal during local verification.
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
        variant.sources.assets?.addGeneratedSourceDirectory(
            packagePetuLicense,
            PackagePetuLicense::outputDirectory,
        )
        variant.outputs.forEach { output ->
            output.versionCode.set(ciVersionCode)
            output.versionName.set(ciVersionName)
        }
    }
}

// Hilt 2.61 brings a metadata reader that rejects Kotlin 2.5 classes.
// Align the processor only, keeping the reader out of the app runtime.
val kotlinMetadataVersion = libs.versions.kotlin.get()
configurations.matching { it.name.startsWith("hiltAnnotationProcessor") }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" && requested.name == "kotlin-metadata-jvm") {
            useVersion(kotlinMetadataVersion)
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
    implementation(project(":core:integrations:googlehealth"))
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
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)

    // Hilt Compose navigation integration (hilt-android/compiler come from petu.hilt)
    implementation(libs.androidx.hilt.navigation.compose)

    // WorkManager with Hilt factories for durable backup, AI and model downloads.
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)

    implementation(libs.androidx.compose.material.icons.extended)
}
