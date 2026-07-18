plugins {
    id("petu.android.library")
    id("petu.hilt")
    alias(libs.plugins.kotlinx.serialization)
}

android {
    namespace = "com.example.petu.core.ai"
}

dependencies {
    api(project(":core:common"))
    implementation(project(":core:network"))
    implementation(project(":core:datastore"))
    implementation(project(":core:security"))

    api(libs.kotlinx.serialization.json)

    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.kotlinx.coroutines.core)
}
