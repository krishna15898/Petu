plugins {
    id("petu.android.library")
    id("petu.compose")
    id("petu.hilt")
}

android {
    namespace = "com.mrperfectlyfine.petu.core.ui"
}

dependencies {
    api(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
}
