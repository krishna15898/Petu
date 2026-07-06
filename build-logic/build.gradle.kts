plugins {
    `kotlin-dsl`
}

group = "com.petu.buildlogic"

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.compiler.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.hilt.gradlePlugin)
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
