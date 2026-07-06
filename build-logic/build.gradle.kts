plugins {
    `kotlin-dsl`
}

group = "com.petu.buildlogic"

dependencies {
    // `implementation`, not `compileOnly`: pluginManager.apply("com.android.application")
    // etc. at runtime needs these plugin classes (and their META-INF/gradle-plugins
    // descriptors) on build-logic's own runtime classpath, not just available for
    // this module's own compilation.
    implementation(libs.android.gradlePlugin)
    implementation(libs.kotlin.gradlePlugin)
    implementation(libs.compose.compiler.gradlePlugin)
    implementation(libs.ksp.gradlePlugin)
    implementation(libs.hilt.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "petu.android.application"
            implementationClass = "PetuAndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "petu.android.library"
            implementationClass = "PetuAndroidLibraryConventionPlugin"
        }
        register("androidFeature") {
            id = "petu.android.feature"
            implementationClass = "PetuAndroidFeatureConventionPlugin"
        }
        register("compose") {
            id = "petu.compose"
            implementationClass = "PetuComposeConventionPlugin"
        }
        register("hilt") {
            id = "petu.hilt"
            implementationClass = "PetuHiltConventionPlugin"
        }
        register("room") {
            id = "petu.room"
            implementationClass = "PetuRoomConventionPlugin"
        }
    }
}
