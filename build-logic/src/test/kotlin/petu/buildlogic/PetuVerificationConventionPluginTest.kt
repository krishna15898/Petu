package petu.buildlogic

import org.gradle.testkit.runner.GradleRunner
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PetuVerificationConventionPluginTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun fixture(): File = temporary.newFolder("project").apply {
        resolve("settings.gradle").writeText(
            "rootProject.name = 'verification-fixture'\n" +
                "include ':core:common', ':core:miniapp', ':core:database', ':feature:finance', ':feature:nutrition'\n"
        )
        resolve("build.gradle").writeText("plugins { id 'petu.verification' }\n")
        listOf("core/common", "core/miniapp", "core/database", "feature/finance", "feature/nutrition")
            .forEach { module ->
                resolve(module).mkdirs()
                resolve("$module/build.gradle").writeText("plugins { id 'java-library' }\n")
            }
        resolve("feature/finance/build.gradle").appendText(
            "dependencies { implementation project(':core:common') }\n"
        )
    }

    private fun runner(root: File) = GradleRunner.create()
        .withProjectDir(root)
        .withTestKitDir(temporary.root.resolve("test-kit"))
        .withPluginClasspath()
        .withArguments(
            "verifyModuleBoundaries", "verifySourceHygiene", "--configuration-cache",
            "--configuration-cache-problems=fail", "--console=plain", "--max-workers=2",
            "-Dorg.gradle.jvmargs=-Xmx768m"
        )

    @Test
    fun `cached checks still see new unsafe source and placeholder files`() {
        val root = fixture()
        assertTrue(runner(root).build().output.contains("Configuration cache entry stored"))
        assertTrue(runner(root).build().output.contains("Configuration cache entry reused"))
        val source = root.resolve("core/common/src/main/kotlin/Probe.kt")
        source.parentFile.mkdirs()
        source.writeText("import android.util." + "Log\nobject Probe\n")
        val unsafe = runner(root).buildAndFail()
        assertTrue(unsafe.output.contains("Configuration cache entry reused"))
        assertTrue(unsafe.output.contains("raw Android Log calls are forbidden"))
        source.delete()
        root.resolve("core/common/.placeholder").writeText("")
        val placeholder = runner(root).buildAndFail()
        assertTrue(placeholder.output.contains("Configuration cache entry reused"))
        assertTrue(placeholder.output.contains("remove placeholder files"))
    }

    @Test
    fun `dependency edits invalidate cached project boundaries`() {
        for ((module, dependency, expected) in listOf(
            Triple("core/common", ":feature:finance", ":core:common must not depend on feature"),
            Triple("feature/finance", ":feature:nutrition", ":feature:finance must not depend on feature"),
            Triple("core/miniapp", ":core:database", ":core:miniapp is contract-only")
        )) {
            val root = fixture()
            assertTrue(runner(root).build().output.contains("Configuration cache entry stored"))
            root.resolve("$module/build.gradle").appendText(
                "dependencies { implementation project('$dependency') }\n"
            )
            val result = runner(root).buildAndFail()
            assertTrue(result.output.contains("cannot be reused"))
            assertTrue(result.output.contains(expected))
            root.deleteRecursively()
        }
    }
}
