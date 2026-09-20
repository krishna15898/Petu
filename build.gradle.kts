import org.gradle.api.artifacts.ProjectDependency

// Cross-module architecture rules are executable, not just documentation.
tasks.register("verifyModuleBoundaries") {
    group = "verification"
    description = "Fails on forbidden core→feature or feature→feature project dependencies."

    doLast {
        subprojects.forEach { project ->
            val projectDependencies = mutableSetOf<String>()
            project.configurations.forEach { configuration ->
                configuration.dependencies
                    .withType(ProjectDependency::class.java)
                    .forEach { dependency ->
                        if (dependency.path != project.path) projectDependencies += dependency.path
                    }
            }

            when {
                project.path.startsWith(":feature:") -> {
                    val forbidden = projectDependencies.filter { it.startsWith(":feature:") }
                    check(forbidden.isEmpty()) {
                        "${project.path} must not depend on feature modules: $forbidden"
                    }
                }
                project.path.startsWith(":core:") -> {
                    val forbidden = projectDependencies.filter { it.startsWith(":feature:") }
                    check(forbidden.isEmpty()) {
                        "${project.path} must not depend on feature modules: $forbidden"
                    }
                }
            }

            if (project.path == ":core:miniapp") {
                val allowedCore = setOf(":core:common", ":core:designsystem")
                val forbiddenCore = projectDependencies.filter {
                    it.startsWith(":core:") && it !in allowedCore
                }
                check(forbiddenCore.isEmpty()) {
                    ":core:miniapp is contract-only; forbidden core dependencies: $forbiddenCore"
                }
            }
        }
    }
}


tasks.register("verifySourceHygiene") {
    group = "verification"
    description = "Rejects privacy-unsafe logging and basic source hygiene regressions."

    doLast {
        val violations = mutableListOf<String>()
        val sources = fileTree(rootDir) {
            include("**/src/**/*.kt")
            exclude("**/build/**")
        }

        sources.files.sortedBy { it.path }.forEach { file ->
            val relative = file.relativeTo(rootDir).invariantSeparatorsPath
            val text = file.readText()

            if (relative != "core/common/src/main/java/com/example/petu/core/common/PetuDiagnostics.kt") {
                if ("printStackTrace(" in text) {
                    violations += "$relative: use PetuDiagnostics instead of printStackTrace"
                }
                if ("android.util.Log" in text || Regex("""\bLog\.(d|i|w|e|v)\(""").containsMatchIn(text)) {
                    violations += "$relative: raw Android Log calls are forbidden; use PetuDiagnostics"
                }
            }

            text.lineSequence().forEachIndexed { index, line ->
                if (line.endsWith(' ') || line.endsWith('\t')) {
                    violations += "$relative:${index + 1}: trailing whitespace"
                }
            }
            if (text.isNotEmpty() && !text.endsWith("\n")) {
                violations += "$relative: missing final newline"
            }
        }

        fileTree(rootDir) {
            include("**/.placeholder")
            exclude("**/build/**")
        }.files.forEach { file ->
            violations += "${file.relativeTo(rootDir).invariantSeparatorsPath}: remove placeholder files"
        }

        check(violations.isEmpty()) {
            "Source hygiene violations:\n" + violations.joinToString("\n")
        }
    }
}
