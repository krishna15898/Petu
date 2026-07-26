plugins {
    id("petu.android.library")
    id("petu.hilt")
    alias(libs.plugins.kotlinx.serialization)
}

android {
    namespace = "com.example.petu.core.ai"
}

dependencies {
    api(project(":core:common"))
    implementation(project(":core:network"))
    implementation(project(":core:datastore"))
    implementation(project(":core:security"))

    api(libs.kotlinx.serialization.json)

    // LocalLlmProvider (LiteRT-LM inference) + ModelManager (WorkManager download)
    implementation(libs.litertlm.android)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    // NotificationCompat/NotificationManagerCompat for ModelDownloadWorker's
    // foreground-service notification.
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.kotlinx.coroutines.core)
}
