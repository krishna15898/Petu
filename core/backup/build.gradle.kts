plugins {
    id("petu.android.library")
    id("petu.hilt")
    alias(libs.plugins.kotlinx.serialization)
}

android {
    namespace = "com.example.petu.core.backup"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:miniapp"))

    api(libs.kotlinx.serialization.json)
}
