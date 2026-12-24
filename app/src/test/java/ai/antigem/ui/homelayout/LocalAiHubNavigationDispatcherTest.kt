package ai.antigem.ui.homelayout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Focused unit tests for the Local AI Hub navigation dispatcher contract:
 * every declared tab id maps to a screen composable base name.
 */
class LocalAiHubNavigationDispatcherTest {

    @Test
    fun allEightTabIdsAreDeclared() {
        assertEquals(
            listOf("discover", "installed", "running", "downloads", "runtimes", "hosts", "sources", "litert"),
            LOCAL_AI_HUB_TABS.map { it.id }
        )
    }

    @Test
    fun everyTabIdMapsToAUniqueScreenComposableBaseName() {
        val names = LOCAL_AI_HUB_TABS.map { it.screenComposableBaseName() }
        assertEquals(names.distinct().size, names.size)
        assertEquals(
            listOf(
                "LocalAiHubDiscover",
                "LocalAiHubInstalled",
                "LocalAiHubRunning",
                "LocalAiHubDownloads",
                "LocalAiHubRuntimes",
                "LocalAiHubHosts",
                "LocalAiHubSources",
                "LocalAiHubLiteRt"
            ),
            names
        )
    }

    @Test
    fun unknownTabIdIsRejected() {
        val tab = LocalAiHubTab(id = "bogus", title = "Bogus")
        try {
            tab.screenComposableBaseName()
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertEquals("unknown tab id bogus", e.message)
        }
    }

    @Test
    fun firstTabIsDiscover() {
        assertEquals("discover", LOCAL_AI_HUB_TABS.first().id)
    }
}
