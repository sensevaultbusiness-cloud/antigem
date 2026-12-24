package ai.antigem.data.hostfit

import ai.antigem.data.licence.LicenseClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadPreflightTest {

    private fun preflight(userConfirmed: Boolean) = buildDownloadPreflight(
        artifactTotalBytes = 1000,
        optionalExtraBytes = 10,
        freeStorageBytes = 10000,
        temporarySpaceBytes = 500,
        expectedMemoryMb = 512,
        selectedRuntime = "llamacpp",
        runtimeDownloadSizeBytes = null,
        licence = LicenseClass.PERMISSIVE_OSI,
        gated = false,
        hostIsLocal = true,
        resumeSupported = true
).copy(userConfirmed = userConfirmed)

    @Test
    fun needsUserConfirmationBeforeDownload() {
        val p = preflight(false)
        assertFalse(canBeginDownload(p))
    }

    @Test
    fun canBeginAfterConfirmationWithEnoughStorage() {
        val p = preflight(true)
        assertTrue(canBeginDownload(p))
    }

    @Test
    fun insufficientStorageBlocksDownloadEvenWhenConfirmed() {
        val p = preflight(true).copy(freeStorageBytes = 500)
        assertFalse(canBeginDownload(p))
    }
}
