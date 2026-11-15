package petu.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

class PetuVerificationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        require(target == target.rootProject) { "petu.verification is a root-project plugin" }
        val boundaries = target.tasks.register("verifyModuleBoundaries", VerifyModuleBoundaries::class.java) {
            group = "verification"
            description = "Fails on forbidden core/feature project dependencies."
        }
        target.tasks.register("verifySourceHygiene", VerifySourceHygiene::class.java) {
            group = "verification"
            description = "Rejects privacy-unsafe logging and basic source hygiene regressions."
            sourceRoot.set(target.layout.projectDirectory)
            sources.from(target.fileTree(target.rootDir) {
                include("**/src/**/*.kt")
                exclude("**/build/**")
            })
            placeholders.from(target.fileTree(target.rootDir) {
                include("**/.placeholder")
                exclude("**/build/**")
            })
        }
        target.gradle.projectsEvaluated {
            val dependencies = target.subprojects.associate { module ->
                module.path to module.configurations.flatMap { configuration ->
                    configuration.dependencies.withType(ProjectDependency::class.java).map { it.path }
                }.filter { it != module.path }.distinct().sorted()
            }
            boundaries.configure { projectDependencies.set(dependencies) }
        }
    }
}

@DisableCachingByDefault(because = "A cheap assertion without output artifacts")
abstract class VerifyModuleBoundaries : DefaultTask() {
    @get:Input
    abstract val projectDependencies: MapProperty<String, List<String>>

    @TaskAction
    fun verify() {
        projectDependencies.get().forEach { (module, dependencies) ->
            if (module.startsWith(":core:") || module.startsWith(":feature:")) {
                val forbidden = dependencies.filter { it.startsWith(":feature:") }
                check(forbidden.isEmpty()) { "$module must not depend on feature modules: $forbidden" }
            }
            if (module == ":core:miniapp") {
                val allowed = setOf(":core:common", ":core:designsystem")
                val forbidden = dependencies.filter { it.startsWith(":core:") && it !in allowed }
                check(forbidden.isEmpty()) {
                    ":core:miniapp is contract-only; forbidden core dependencies: $forbidden"
                }
            }
        }
    }
}

@DisableCachingByDefault(because = "A cheap assertion without output artifacts")
abstract class VerifySourceHygiene : DefaultTask() {
    @get:Internal
    abstract val sourceRoot: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val placeholders: ConfigurableFileCollection

    @TaskAction
    fun verify() {
        val root = sourceRoot.get().asFile
        val violations = mutableListOf<String>()
        sources.files.sortedBy { it.path }.forEach { file ->
            val relative = file.relativeTo(root).invariantSeparatorsPath
            val text = file.readText()
            if (relative != "core/common/src/main/java/com/mrperfectlyfine/petu/core/common/PetuDiagnostics.kt") {
                // Split these literals so the validator does not flag itself.
                if ("printStackTrace" + "(" in text) {
                    violations += "$relative: use PetuDiagnostics instead of printStackTrace"
                }
                if ("android.util." + "Log" in text || Regex("""\bLog\.(d|i|w|e|v)\(""").containsMatchIn(text)) {
                    violations += "$relative: raw Android Log calls are forbidden; use PetuDiagnostics"
                }
            }
            text.lineSequence().forEachIndexed { index, line ->
                if (line.endsWith(' ') || line.endsWith('\t')) {
                    violations += "$relative:${index + 1}: trailing whitespace"
                }
            }
        }
        placeholders.files.forEach { file ->
            violations += "${file.relativeTo(root).invariantSeparatorsPath}: remove placeholder files"
        }
        check(violations.isEmpty()) { "Source hygiene violations:\n" + violations.joinToString("\n") }
    }
}
