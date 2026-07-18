package petu.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class PetuAndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.pluginManager.apply("com.android.library")
        target.pluginManager.apply("org.jetbrains.kotlin.android")

        target.extensions.configure<LibraryExtension> {
            target.configureAndroidCommon(this)
        }

        // Every module gets local unit test support for free - individual modules
        // shouldn't each have to remember to add this to write a testDebugUnitTest.
        target.dependencies {
            add("testImplementation", target.libs.findLibrary("junit").get())
        }
    }
}
