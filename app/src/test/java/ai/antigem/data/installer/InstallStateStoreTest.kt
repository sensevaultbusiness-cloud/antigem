package ai.antigem.data.installer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File

class InstallStateStoreTest {

    @Before
    fun setUp() {
        InstallStateStore.detach()
    }

    @Test
    fun saveAndGet() {
        val rec = InstallRecord("pkg-1", "INSTALLED", finalPath = "/data/pkg-1")
        InstallStateStore.save(rec)
        assertEquals(rec, InstallStateStore.get("pkg-1"))
    }

    @Test
    fun getUnknownReturnsNull() {
        assertNull(InstallStateStore.get("missing"))
    }

    @Test
    fun removeDeletesRecord() {
        InstallStateStore.save(InstallRecord("pkg-2", "INSTALLED", finalPath = "/data/pkg-2"))
        InstallStateStore.remove("pkg-2")
        assertNull(InstallStateStore.get("pkg-2"))
    }

    @Test
    fun snapshotAndRestorePreserveRecords() {
        InstallStateStore.save(InstallRecord("pkg-3", "INSTALLED", finalPath = "/data/pkg-3"))
        val snap = InstallStateStore.snapshot()
        assertEquals(1, snap.size)
        InstallStateStore.remove("pkg-3")
        assertNull(InstallStateStore.get("pkg-3"))
        InstallStateStore.restore(snap)
        assertEquals("/data/pkg-3", InstallStateStore.get("pkg-3")?.finalPath)
    }

    @Test
    fun recordsPersistAcrossReattach() {
        val f = File.createTempFile("install-state", ".json")
        InstallStateStore.attach(f)
        InstallStateStore.save(InstallRecord("pkg-4", "INSTALLED", finalPath = "/data/pkg-4"))
        // simulate an app restart: reattaching loads the persisted manifest (spec Feature B §4.3)
        InstallStateStore.attach(f)
        val rec = InstallStateStore.get("pkg-4")
        assertNotNull(rec)
        assertEquals("INSTALLED", rec!!.status)
        assertEquals("/data/pkg-4", rec.finalPath)
        // removal persists too
        InstallStateStore.remove("pkg-4")
        InstallStateStore.attach(f)
        assertNull(InstallStateStore.get("pkg-4"))
    }
}
