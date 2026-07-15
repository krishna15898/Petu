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
        buildConfigField(
            "String",
            "FITBIT_CLIENT_ID",
            "\"${localProperties.getProperty("FITBIT_CLIENT_ID") ?: ""}\""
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

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:network"))
    implementation(project(":core:security"))

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
}
