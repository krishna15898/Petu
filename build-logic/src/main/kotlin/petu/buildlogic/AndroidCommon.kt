package petu.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project

/**
 * Shared SDK-level pinning for every Android module. AGP 9's built-in Kotlin
 * inherits its JVM target from compileOptions.targetCompatibility, so Java/Kotlin
 * stay aligned without configuring KotlinCompile tasks through the legacy plugin.
 */
internal fun Project.configureAndroidCommon(
    commonExtension: CommonExtension,
) {
    commonExtension.compileSdk = libs.intVersion("compileSdk")
    commonExtension.defaultConfig.minSdk = libs.intVersion("minSdk")
    commonExtension.compileOptions.sourceCompatibility = JavaVersion.VERSION_11
    commonExtension.compileOptions.targetCompatibility = JavaVersion.VERSION_11

}
