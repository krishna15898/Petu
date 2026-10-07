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



val preflight = tasks.register("preflight") {
    group = "verification"
    description = "Fast compile-only gate for production, unit-test, and androidTest sources."
    dependsOn("verifyModuleBoundaries", "verifySourceHygiene")
}

val verify = tasks.register("verify") {
    group = "verification"
    description = "Runs CI unit-test and debug/androidTest build gates (lint is local only)."
}

val ciUnitTest = tasks.register("ciUnitTest") {
    group = "verification"
    description = "Runs unit tests in every Android module without lint or APK packaging."
    dependsOn("verifyModuleBoundaries", "verifySourceHygiene")
}

val ciBuild = tasks.register("ciBuild") {
    group = "verification"
    description = "Builds the debug APK and compiles production/androidTest sources without lint."
    dependsOn("verifyModuleBoundaries", "verifySourceHygiene")
}

val lintLocal = tasks.register("lintLocal") {
    group = "verification"
    description = "Runs debug lint in every Android module locally; never part of hosted CI."
}

gradle.projectsEvaluated {
    val compileChecks = subprojects.flatMap { subproject ->
        listOfNotNull(
            subproject.tasks.findByName("compileDebugKotlin"),
            subproject.tasks.findByName("compileDebugJavaWithJavac"),
            subproject.tasks.findByName("compileDebugUnitTestKotlin"),
            subproject.tasks.findByName("compileDebugUnitTestJavaWithJavac"),
            subproject.tasks.findByName("compileDebugAndroidTestKotlin"),
            subproject.tasks.findByName("compileDebugAndroidTestJavaWithJavac"),
        )
    }
    preflight.configure {
        dependsOn(compileChecks)
    }

    ciUnitTest.configure {
        dependsOn(subprojects.mapNotNull { it.tasks.findByName("testDebugUnitTest") })
    }
    lintLocal.configure {
        dependsOn(subprojects.mapNotNull { it.tasks.findByName("lintDebug") })
    }
    ciBuild.configure {
        dependsOn(compileChecks.filterNot { "UnitTest" in it.name })
        dependsOn(project(":app").tasks.getByName("assembleDebug"))
    }
    verify.configure {
        dependsOn(ciUnitTest, ciBuild)
    }
}
