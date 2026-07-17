plugins {
    id("petu.android.library")
    id("petu.compose")
    id("petu.hilt")
    alias(libs.plugins.kotlinx.serialization)
}

android {
    namespace = "com.example.petu.core.miniapp"
}

dependencies {
    api(libs.androidx.navigation.compose)
    api(libs.kotlinx.serialization.json)
    api(libs.androidx.work.runtime.ktx)
}
