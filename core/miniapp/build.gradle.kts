plugins {
    id("petu.android.library")
    id("petu.compose")
    id("petu.hilt")
}

android {
    namespace = "com.example.petu.core.miniapp"
}

dependencies {
    api(libs.androidx.navigation.compose)
}
