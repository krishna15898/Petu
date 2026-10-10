plugins {
    id("petu.android.library")
    id("petu.hilt")
}

android {
    namespace = "com.example.petu.core.common"
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.kotlinx.coroutines.test)
}
