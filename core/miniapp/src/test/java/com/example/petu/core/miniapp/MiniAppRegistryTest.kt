package com.example.petu.core.miniapp

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Contract tests for [MiniAppRegistry]'s own invariants (see 05-roadmap.md's
 * verification strategy). Exercising the real, Hilt-provided set of feature
 * modules' [MiniApp]s needs an instrumented test (they're only visible from
 * :app, which depends on every feature module) - these use synthetic [MiniApp]s
 * instead, scoped to what the registry itself is responsible for enforcing.
 */
class MiniAppRegistryTest {

    private val fakeIcon: ImageVector by lazy {
        ImageVector.Builder(
            name = "fake",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).build()
    }

    private fun fakeApp(id: String, order: Int = 0, displayName: String = id): MiniApp = object : MiniApp {
        override val manifest = MiniAppManifest(
            id = id,
            displayName = displayName,
            icon = fakeIcon,
            entryRoute = "route/$id",
            order = order,
        )

        override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {}
    }

    @Test
    fun `apps are exposed sorted by manifest order, not registration order`() {
        val registry = MiniAppRegistry(setOf(fakeApp("c", order = 2), fakeApp("a", order = 0), fakeApp("b", order = 1)))

        assertEquals(listOf("a", "b", "c"), registry.apps.map { it.manifest.id })
    }

    @Test
    fun `byId finds a registered app`() {
        val registry = MiniAppRegistry(setOf(fakeApp("todo"), fakeApp("notes")))

        assertEquals("todo", registry.byId("todo")?.manifest?.id)
    }

    @Test
    fun `byId returns null for an unregistered id`() {
        val registry = MiniAppRegistry(setOf(fakeApp("todo")))

        assertNull(registry.byId("nonexistent"))
    }

    @Test
    fun `construction rejects two apps sharing the same id`() {
        assertThrows(IllegalArgumentException::class.java) {
            MiniAppRegistry(setOf(fakeApp("todo", order = 0), fakeApp("todo", order = 1)))
        }
    }

    @Test
    fun `construction rejects a blank manifest id`() {
        assertThrows(IllegalArgumentException::class.java) {
            MiniAppRegistry(setOf(fakeApp("  ")))
        }
    }

    @Test
    fun `construction rejects a blank manifest displayName`() {
        assertThrows(IllegalArgumentException::class.java) {
            MiniAppRegistry(setOf(fakeApp("todo", displayName = "")))
        }
    }

    @Test
    fun `an empty app set is valid`() {
        val registry = MiniAppRegistry(emptySet())

        assertEquals(emptyList<MiniApp>(), registry.apps)
    }
}
