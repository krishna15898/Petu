plugins {
    id("petu.android.feature")
    id("petu.room")
    alias(libs.plugins.kotlinx.serialization)
}

android {
    namespace = "com.example.petu.feature.todo"
}

dependencies {
    implementation(project(":core:backup"))
    implementation(project(":core:database"))

    implementation(libs.androidx.core.ktx)

    // Reminder scheduling: WorkManager fallback + Hilt-aware workers, notifications
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
}
