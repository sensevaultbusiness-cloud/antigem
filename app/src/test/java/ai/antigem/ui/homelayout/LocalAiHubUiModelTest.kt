package ai.antigem.ui.homelayout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAiHubUiModelTest {

    @Test
    fun eightTabsMatchSpecSection11() {
        assertEquals(8, LOCAL_AI_HUB_TABS.size)
        val expected = listOf(
            "discover" to "Discover",
            "installed" to "Installed",
            "running" to "Running",
            "downloads" to "Downloads",
            "runtimes" to "Runtimes",
            "hosts" to "Devices / Hosts",
            "sources" to "Sources",
            "litert" to "Existing On-device LiteRT"
        )
        assertEquals(expected, LOCAL_AI_HUB_TABS.map { it.id to it.title })
    }

    @Test
    fun tabsAreUnique() {
        val ids = LOCAL_AI_HUB_TABS.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.containsAll(listOf("discover", "installed", "running", "downloads", "runtimes", "hosts", "sources", "litert")))
    }
}
