plugins {
    id("petu.android.feature")
    id("petu.room")
    alias(libs.plugins.kotlinx.serialization)
}

android {
    namespace = "com.example.petu.feature.todo"
}

dependencies {
    // :core:common/:core:designsystem/:core:miniapp still aren't used - reminders
    // don't need them either. They'll come in P6.5 (UI + TodoMiniApp registration).
    implementation(project(":core:database"))

    implementation(libs.kotlinx.serialization.json)

    // Reminder scheduling: WorkManager fallback + Hilt-aware workers, notifications
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.core.ktx)
}
