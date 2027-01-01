import org.gradle.api.tasks.testing.Test

plugins {
    id("petu.verification")
}

// One runner/compile graph. Gradle's worker budget also bounds concurrent test JVMs.
// Included-build TestKit tests retain their serial default (nested Gradle daemons).
val unitTestForks = providers.gradleProperty("petu.unitTestForks").map { value ->
    require(value in listOf("1", "2")) { "petu.unitTestForks must be 1 or 2." }
    value.toInt()
}.orElse(1)
val guavaAndroidVersion = libs.versions.guava.get()
val guavaJreVersion = libs.versions.guavaJre.get()
// AGP resolves its lint tool separately from build-logic. Keep these constraints
// off Android runtime classpaths and let newer compatible versions win.
val lintHostConstraints = listOf(
    "com.google.guava:guava:$guavaJreVersion",
    "org.apache.commons:commons-lang3:${libs.versions.hostCommonsLang.get()}",
    "org.apache.httpcomponents:httpclient:${libs.versions.hostHttpClient.get()}",
    "org.bouncycastle:bcpkix-jdk18on:${libs.versions.hostBouncyCastle.get()}",
    "org.bouncycastle:bcprov-jdk18on:${libs.versions.hostBouncyCastle.get()}",
)
subprojects {
    val projectConstraints = dependencies.constraints
    // Libraries resolve independently of the final app's Nutrition constraint.
    configurations.matching {
        !it.name.contains("UnitTest") && (
            it.name.endsWith("CompileClasspath") ||
                it.name.endsWith("RuntimeClasspath") ||
                it.name.endsWith("LintChecksClasspath")
        )
    }.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group == "com.google.guava" && requested.name == "guava" &&
                requested.version == "33.5.0-android"
            ) {
                useVersion(guavaAndroidVersion)
                because("GHSA-xxph-c9ww-hj94 in transitive Android Guava")
            }
        }
    }
    configurations.matching { it.name == "androidLintTool" }.configureEach {
        for (coordinate in lintHostConstraints) {
            projectConstraints.add(name, coordinate) {
                because("Apply the build host security floors to Android lint")
            }
        }
    }
    tasks.withType<Test>().configureEach {
        maxParallelForks = unitTestForks.get()
    }
    pluginManager.withPlugin("com.google.devtools.ksp") {
        val constraints = dependencies.constraints
        configurations.matching { it.name == "ksp" || it.name == "kspTest" }.configureEach {
            constraints.add(name, "com.google.guava:guava:$guavaJreVersion") {
                because("GHSA-xxph-c9ww-hj94 in KSP processor dependencies")
            }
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
    description = "Runs unit-test and debug/androidTest build gates (lint is a separate task)."
}

val ciUnitTest = tasks.register("ciUnitTest") {
    group = "verification"
    description = "Runs unit tests in every Android module without lint or APK packaging."
    dependsOn("verifyModuleBoundaries", "verifySourceHygiene")
    dependsOn(gradle.includedBuild("build-logic").task(":test"))
}

val ciBuild = tasks.register("ciBuild") {
    group = "verification"
    description = "Builds the debug APK and compiles production/androidTest sources without lint."
    dependsOn("verifyModuleBoundaries", "verifySourceHygiene")
}

val lintLocal = tasks.register("lintLocal") {
    group = "verification"
    description = "Runs debug lint in every Android module for local verification."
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
