// In app/build.gradle.kts (near the top)
import java.util.Properties // Ensure this import is present at the top of your script block if needed

val localProperties = Properties() // Use the imported Properties
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.kotlinx.serialization)

    id("kotlin-kapt")
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "com.example.petu"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.nutritrack"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

    // Add this block
    buildFeatures {
        buildConfig = true
    }

    // Add this block inside the `android { ... }` block
    defaultConfig {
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
            "FITBIT_CREATE_FOOD_LOG_URL",
            "\"${localProperties.getProperty("FITBIT_CREATE_FOOD_LOG_URL") ?: ""}\""
        )
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.documentfile)
    testImplementation(libs.junit)
    implementation("androidx.navigation:navigation-compose:2.9.0") // Use the latest version
    // Room dependencies
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Kotlinx Serialization
    implementation(libs.kotlinx.serialization.json)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    // CameraX
    val cameraxVersion = "1.3.4" // Use the latest stable version
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")

    // Coil for image loading
    implementation("io.coil-kt:coil-compose:2.6.0") // Use the latest version
    implementation("com.google.accompanist:accompanist-permissions:0.35.1-alpha")

    // Hilt for Dependency Injection
    implementation("com.google.dagger:hilt-android:2.51.1")
    kapt("com.google.dagger:hilt-compiler:2.51.1")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    // Ktor for Networking
    val ktorVersion = "2.3.11"
    implementation("io.ktor:ktor-client-core:$ktorVersion")
    implementation("io.ktor:ktor-client-cio:$ktorVersion") // Or another engine
    implementation("io.ktor:ktor-client-content-negotiation:$ktorVersion")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")

    // Kotlinx Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")

    implementation("androidx.datastore:datastore-preferences:1.1.1")
//    implementation("com.google.mediapipe:tasks-genai:0.10.24")
    implementation("androidx.compose.material:material-icons-extended-android:1.6.8")

    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.security:security-crypto:1.0.0")
}
