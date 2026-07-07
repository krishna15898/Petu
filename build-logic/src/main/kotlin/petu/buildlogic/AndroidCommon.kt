package petu.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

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
    commonExtension.compileOptions.sourceCompatibility = JavaVersion.VERSION_11
    commonExtension.compileOptions.targetCompatibility = JavaVersion.VERSION_11

    // Every module must pin the same Kotlin JVM target as its Java
    // compileOptions above - Kotlin's own KSP/compile tasks otherwise default
    // to the JDK running Gradle (17 in CI), which conflicts with the Java 11
    // compileOptions and fails the build ("Inconsistent JVM-target
    // compatibility ... compileDebugJavaWithJavac (1.8) and kspDebugKotlin
    // (17)").
    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_11)
    }
}
