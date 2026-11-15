plugins {
    id("petu.android.library")
    id("petu.compose")
}

android {
    namespace = "com.mrperfectlyfine.petu.core.designsystem"
}

dependencies {
    implementation(libs.androidx.compose.material.icons.extended)
}
