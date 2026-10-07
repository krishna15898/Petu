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
    implementation(libs.compose.compiler.gradlePlugin)
    implementation(libs.ksp.gradlePlugin)
    implementation(libs.hilt.gradlePlugin)
    testImplementation(gradleTestKit())
    testImplementation(libs.junit)
}

gradlePlugin {
    plugins {
        register("verification") {
            id = "petu.verification"
            implementationClass = "petu.buildlogic.PetuVerificationConventionPlugin"
        }
        register("androidApplication") {
            id = "petu.android.application"
            implementationClass = "petu.buildlogic.PetuAndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "petu.android.library"
            implementationClass = "petu.buildlogic.PetuAndroidLibraryConventionPlugin"
        }
        register("androidFeature") {
            id = "petu.android.feature"
            implementationClass = "petu.buildlogic.PetuAndroidFeatureConventionPlugin"
        }
        register("compose") {
            id = "petu.compose"
            implementationClass = "petu.buildlogic.PetuComposeConventionPlugin"
        }
        register("hilt") {
            id = "petu.hilt"
            implementationClass = "petu.buildlogic.PetuHiltConventionPlugin"
        }
        register("room") {
            id = "petu.room"
            implementationClass = "petu.buildlogic.PetuRoomConventionPlugin"
        }
    }
}
