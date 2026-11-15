plugins {
    id("petu.android.library")
}

android {
    namespace = "com.mrperfectlyfine.petu.core.network"
}

dependencies {
    api(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
}
