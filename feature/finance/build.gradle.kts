plugins {
    id("petu.android.feature")
    id("petu.distribution.flavors")
    id("petu.room")
    alias(libs.plugins.kotlinx.serialization)
}

android {
    namespace = "com.example.petu.feature.finance"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:miniapp"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":core:ai"))

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.datastore.preferences)

    // Ingest scan scheduling: WorkManager + Hilt-aware workers (mirrors feature/todo's reminders)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
}
