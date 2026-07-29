plugins {
    id("petu.android.library")
    id("petu.compose")
}

android {
    namespace = "com.example.petu.core.designsystem"
}

dependencies {
    implementation(libs.androidx.compose.material.icons.extended)
}
