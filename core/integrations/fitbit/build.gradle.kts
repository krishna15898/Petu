import java.util.Properties

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}

plugins {
    id("petu.android.library")
    id("petu.hilt")
    alias(libs.plugins.kotlinx.serialization)
}

android {
    namespace = "com.example.petu.core.integrations.fitbit"

    defaultConfig {
        // The only actually-secret Fitbit value - the OAuth/API endpoints are public,
        // stable URLs and live in FitbitConfig.kt instead.
        buildConfigField(
            "String",
            "FITBIT_CLIENT_ID",
            "\"${localProperties.getProperty("FITBIT_CLIENT_ID") ?: ""}\""
        )
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:network"))
    implementation(project(":core:security"))

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.ktor.serialization.kotlinx.json)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.robolectric)
}
