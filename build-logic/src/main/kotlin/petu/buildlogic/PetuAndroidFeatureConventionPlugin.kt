package petu.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Bundles the plugins every `:feature:*` module needs. No project(":core:*")
 * dependencies are wired here yet — those cores don't exist until P1/P2;
 * feature modules add them explicitly until this plugin grows that list.
 */
class PetuAndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.pluginManager.apply("petu.android.library")
        target.pluginManager.apply("petu.compose")
        target.pluginManager.apply("petu.hilt")
    }
}
