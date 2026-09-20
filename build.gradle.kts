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
