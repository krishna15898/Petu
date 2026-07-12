plugins {
    id("petu.android.library")
    id("petu.hilt")
}

android {
    namespace = "com.example.petu.core.security"
}

dependencies {
    api(libs.androidx.security.crypto)
}
