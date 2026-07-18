package petu.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class PetuAndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.pluginManager.apply("com.android.application")
        target.pluginManager.apply("org.jetbrains.kotlin.android")

        target.extensions.configure<ApplicationExtension> {
            target.configureAndroidCommon(this)
            defaultConfig.targetSdk = target.libs.intVersion("targetSdk")
        }

        // Mirrors petu.android.library's local unit test wiring - :app is the one
        // module that doesn't go through that plugin.
        target.dependencies {
            add("testImplementation", target.libs.findLibrary("junit").get())
        }
    }
}
