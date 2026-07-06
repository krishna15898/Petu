package petu.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Project

/**
 * Shared SDK-level pinning for every Android module. Only property-chain
 * assignments here (never `defaultConfig { }` / `buildFeatures { }` block
 * syntax) because CommonExtension's type parameters are star-projected on
 * this shared signature, and Kotlin forbids calling the block-configure
 * overloads (which take the projected type as a lambda receiver) on a
 * star-projected type.
 */
internal fun Project.configureAndroidCommon(
    commonExtension: CommonExtension<*, *, *, *, *, *>,
) {
    commonExtension.compileSdk = libs.intVersion("compileSdk")
    commonExtension.defaultConfig.minSdk = libs.intVersion("minSdk")
}
