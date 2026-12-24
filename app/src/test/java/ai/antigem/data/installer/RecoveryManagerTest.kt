package ai.antigem.data.installer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryManagerTest {

    private val record = InstallManifestRecord(
        packageId = "termux-am",
        executablePath = "/prefix/bin/am",
        configPath = "/prefix/etc/am/config.json",
        status = "INSTALLED"
    )

    @Test
    fun intactManifestIsIntact() {
        val r = RecoveryManager.checkRecovery(record, true, true)
        assertTrue(r.isIntact)
        assertNull(r.note)
    }

    @Test
    fun missingExecutableMakesRecoveryIncomplete() {
        val r = RecoveryManager.checkRecovery(record, false, true)
        assertFalse(r.isIntact)
        assertEquals("Manifest points at a missing path; reinstall required.", r.note)
    }

    @Test
    fun missingConfigMakesRecoveryIncomplete() {
        val r = RecoveryManager.checkRecovery(record, true, false)
        assertFalse(r.isIntact)
    }
}
