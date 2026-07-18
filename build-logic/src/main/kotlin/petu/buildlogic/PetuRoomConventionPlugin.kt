package petu.buildlogic

import com.google.devtools.ksp.gradle.KspExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class PetuRoomConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.pluginManager.apply("com.google.devtools.ksp")

        val libs = target.libs
        target.dependencies {
            add("implementation", libs.findLibrary("androidx-room-runtime").get())
            add("implementation", libs.findLibrary("androidx-room-ktx").get())
            add("ksp", libs.findLibrary("androidx-room-compiler").get())
        }

        // Every @Database should set exportSchema = true to match - committed schema
        // JSON is what lets a future version bump get a real Migration instead of
        // reaching for fallbackToDestructiveMigration (see P10 in 05-roadmap.md).
        target.extensions.configure<KspExtension> {
            arg("room.schemaLocation", "${target.projectDir}/schemas")
        }
    }
}
