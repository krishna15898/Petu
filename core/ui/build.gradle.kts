plugins {
    id("petu.android.library")
    id("petu.compose")
}

android {
    namespace = "com.example.petu.core.ui"
}

dependencies {
    api(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
}
