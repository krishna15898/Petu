plugins {
    id("petu.android.feature")
    id("petu.room")
    alias(libs.plugins.kotlinx.serialization)
}

// Use AGP's public DSL, not the legacy AndroidLibrarySourceSet bridge.
extensions.configure<com.android.build.api.dsl.LibraryExtension> {
    namespace = "com.mrperfectlyfine.petu.feature.finance"
    testOptions.unitTests.isIncludeAndroidResources = true
    sourceSets.getByName("test").resources.srcDir("schemas")
}

dependencies {
    implementation(project(":core:backup"))
    implementation(project(":core:sharing"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":core:network"))
    implementation(project(":core:security"))
    implementation(project(":core:ai"))
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.ktor.serialization.kotlinx.json)
}
