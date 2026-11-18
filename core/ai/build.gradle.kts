plugins {
    id("petu.android.library")
    id("petu.hilt")
    id("petu.room")
    alias(libs.plugins.kotlinx.serialization)
}

android {
    namespace = "com.mrperfectlyfine.petu.core.ai"
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }
}

dependencies {
    api(project(":core:common"))
    implementation(project(":core:network"))
    implementation(project(":core:datastore"))
    implementation(project(":core:database"))
    implementation(project(":core:security"))

    api(libs.kotlinx.serialization.json)
    implementation(libs.ktor.client.cio)

    // LocalLlmProvider (LiteRT-LM inference) + ModelManager (WorkManager download)
    implementation(libs.litertlm.android)
    // Keep Android coroutines explicitly aligned with LiteRT-LM 0.18.0; older
    // runtimes can produce NoSuchMethodError at runtime even when compilation passes.
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    // NotificationCompat/NotificationManagerCompat for ModelDownloadWorker's
    // foreground-service notification.
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.robolectric)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.ktor.serialization.kotlinx.json)
    testImplementation(libs.kotlinx.coroutines.core)
}
