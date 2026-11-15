plugins {
    id("petu.android.library")
    id("petu.hilt")
}

android {
    namespace = "com.mrperfectlyfine.petu.core.security"
}

dependencies {
    implementation(project(":core:common"))
    api(libs.androidx.security.crypto)
}
