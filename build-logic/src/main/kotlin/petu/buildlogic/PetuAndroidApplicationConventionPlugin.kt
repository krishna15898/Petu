package petu.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class PetuAndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.pluginManager.apply("com.android.application")
        target.pluginManager.apply("org.jetbrains.kotlin.android")

        target.extensions.configure<ApplicationExtension> {
            target.configureAndroidCommon(this)
            defaultConfig.targetSdk = target.libs.intVersion("targetSdk")
        }
    }
}
