package ai.antigem.ui.homelayout

import ai.antigem.data.modelhub.ModelInstallState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAiHubScreensModelTest {

    @Test
    fun claudeCodeAddActionIsDisabledWithoutModel() {
        assertEquals(AddToClaudeCodeAction.DISABLED, claudeCodeAddAction(null))
    }

    @Test
    fun claudeCodeAddActionOffersChatOnlyForLoadedLikeStates() {
        assertEquals(AddToClaudeCodeAction.CHAT_ONLY_OFFER, claudeCodeAddAction(ModelInstallState.INSTALLED))
        assertEquals(AddToClaudeCodeAction.CHAT_ONLY_OFFER, claudeCodeAddAction(ModelInstallState.LOADED))
        assertEquals(AddToClaudeCodeAction.CHAT_ONLY_OFFER, claudeCodeAddAction(ModelInstallState.INFERENCE_TEST_PASSED))
        assertEquals(AddToClaudeCodeAction.CHAT_ONLY_OFFER, claudeCodeAddAction(ModelInstallState.TOOL_TEST_FAILED))
    }

    @Test
    fun claudeCodeAddActionIsDisabledForPreLoadStates() {
        val states = listOf(
            ModelInstallState.DISCOVERED,
            ModelInstallState.ACCESS_CHECK_REQUIRED,
            ModelInstallState.DOWNLOAD_READY,
            ModelInstallState.DOWNLOADING,
            ModelInstallState.DOWNLOADED,
            ModelInstallState.INTEGRITY_VERIFIED,
            ModelInstallState.RUNTIME_COMPATIBLE,
            ModelInstallState.HARDWARE_PREFLIGHT_PASSED,
            ModelInstallState.ACCESS_DENIED,
            ModelInstallState.DOWNLOAD_FAILED,
            ModelInstallState.INTEGRITY_FAILED,
            ModelInstallState.INSUFFICIENT_STORAGE,
            ModelInstallState.RUNTIME_UNAVAILABLE,
            ModelInstallState.HARDWARE_UNSUPPORTED,
            ModelInstallState.LOAD_FAILED,
            ModelInstallState.INFERENCE_FAILED,
            ModelInstallState.REMOVED
        )
        states.forEach { s ->
            assertEquals(AddToClaudeCodeAction.DISABLED, claudeCodeAddAction(s), "state $s should be DISABLED")
        }
    }

    @Test
    fun tabLookupMatchesTabIds() {
        val expected = listOf("discover", "installed", "running", "downloads", "runtimes", "hosts", "sources", "litert")
        assertEquals(expected, LOCAL_AI_HUB_TABS.map { it.id })
        LOCAL_AI_HUB_TABS.forEach { tab ->
            assertTrue(tab.isOnScreen(tab.id))
            assertFalse(tab.isOnScreen("other"))
        }
    }

    @Test
    fun tabIdsMapToNewScreenFunctions() {
        val newScreenTabIds = listOf("discover", "installed", "running", "downloads", "runtimes", "hosts", "sources", "litert")
        newScreenTabIds.forEach { id ->
            assertTrue(LOCAL_AI_HUB_TABS.any { it.id == id }, "tab id $id missing")
        }
    }

    @Test
    fun discoverModelUiCarriesModelCardFields() {
        val m = LocalAiHubDiscoverModelUi(
            id = "row-1",
            modelId = "org/model",
            name = "Model",
            publisher = "Publisher",
            licenseClass = "MIT",
            gated = false
        )
        assertEquals("row-1", m.id)
        assertEquals("org/model", m.modelId)
        assertEquals("Model", m.name)
        assertEquals("Publisher", m.publisher)
        assertEquals("MIT", m.licenseClass)
        assertFalse(m.gated)
    }

    @Test
    fun installedModelUiCarriesInstallState() {
        val m = LocalAiHubInstalledModelUi(id = "row-2", modelId = "org/model", state = "INSTALLED")
        assertEquals("row-2", m.id)
        assertEquals("org/model", m.modelId)
        assertEquals("INSTALLED", m.state)
    }

    @Test
    fun runningModelUiCarriesRuntimeStatus() {
        val m = LocalAiHubRunningModelUi(id = "row-3", modelId = "org/model", runtimeId = "rt-1", status = "RUNNING")
        assertEquals("row-3", m.id)
        assertEquals("org/model", m.modelId)
        assertEquals("rt-1", m.runtimeId)
        assertEquals("RUNNING", m.status)
    }
}
