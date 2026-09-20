package petu.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * Common feature baseline: Android library + Compose + Hilt plus the contracts/UI
 * every mini-app uses. Optional infrastructure (Room/database, DataStore, AI,
 * security, WorkManager, integrations) stays explicit in the owning feature.
 */
class PetuAndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.pluginManager.apply("petu.android.library")
        target.pluginManager.apply("petu.compose")
        target.pluginManager.apply("petu.hilt")

        val libs = target.libs
        target.dependencies {
            add("implementation", target.project(":core:common"))
            add("implementation", target.project(":core:designsystem"))
            add("implementation", target.project(":core:ui"))
            add("implementation", target.project(":core:miniapp"))
            add("implementation", libs.findLibrary("kotlinx-serialization-json").get())
            add("implementation", libs.findLibrary("androidx-navigation-compose").get())
            add("implementation", libs.findLibrary("androidx-hilt-navigation-compose").get())
            add("implementation", libs.findLibrary("androidx-lifecycle-runtime-ktx").get())
            add("implementation", libs.findLibrary("androidx-activity-compose").get())
            add("implementation", libs.findLibrary("androidx-compose-material-icons-extended").get())
        }
    }
}
