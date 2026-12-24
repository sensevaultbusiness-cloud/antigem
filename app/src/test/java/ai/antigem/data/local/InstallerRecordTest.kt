package ai.antigem.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstallerRecordTest {

    @Test
    fun storeAndGet() {
        val r = InstallerRecord(
            packageId = "com.example", sourceUrl = "https://x/y.zip", version = "1.0",
            runtime = "linux", arch = "arm64", installDir = "/s", executablePath = "/s/bin/x",
            status = "INSTALLED"
        )
        InstallerRecordStore.save(r)
        assertEquals(r, InstallerRecordStore.get("com.example"))
        assertNull(InstallerRecordStore.get("missing"))
    }

    @Test
    fun updateStatus() {
        val r = InstallerRecord("p", "u", "1", "r", "a", "/d", "/e", status = "NOT_INSTALLED")
        InstallerRecordStore.save(r)
        InstallerRecordStore.updateStatus("p", "INSTALLED")
        assertEquals("INSTALLED", InstallerRecordStore.get("p")!!.status)
    }
}
