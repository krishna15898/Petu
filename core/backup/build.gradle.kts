plugins {
    id("petu.android.library")
    id("petu.hilt")
    alias(libs.plugins.kotlinx.serialization)
}

android {
    namespace = "com.mrperfectlyfine.petu.core.backup"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:miniapp"))
    implementation(project(":core:datastore"))
    implementation(project(":core:security"))

    api(libs.kotlinx.serialization.json)
    implementation(libs.androidx.documentfile)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.androidx.room.runtime)
}
