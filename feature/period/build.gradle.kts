plugins {
    id("petu.android.feature")
    id("petu.room")
    alias(libs.plugins.kotlinx.serialization)
}

extensions.configure<com.android.build.api.dsl.LibraryExtension> {
    namespace = "com.example.petu.feature.period"
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(project(":core:backup"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))

    implementation(libs.androidx.datastore.preferences)
    testImplementation(libs.robolectric)
    testImplementation(libs.mockito.kotlin)
}
