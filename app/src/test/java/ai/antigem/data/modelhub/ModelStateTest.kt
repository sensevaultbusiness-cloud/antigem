package ai.antigem.data.modelhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelStateTest {

    @Test
    fun discoveredCanGoToAccessCheckOrDownloadReady() {
        assertEquals(ModelInstallState.ACCESS_CHECK_REQUIRED, advanceModelState(ModelInstallState.DISCOVERED, "ACCESS_CHECK_REQUIRED"))
        assertEquals(ModelInstallState.DOWNLOAD_READY, advanceModelState(ModelInstallState.DISCOVERED, "DOWNLOAD_READY"))
    }

    @Test
    fun invalidTransitionIsNull() {
        assertNull(advanceModelState(ModelInstallState.DISCOVERED, "DOWNLOADING"))
        assertNull(advanceModelState(ModelInstallState.INSTALLED, "REMOVED"))
    }

    @Test
    fun installedToLoadedAllowed() {
        assertEquals(ModelInstallState.LOADED, advanceModelState(ModelInstallState.INSTALLED, "LOADED"))
    }
}
