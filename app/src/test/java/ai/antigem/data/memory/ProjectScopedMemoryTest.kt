package ai.antigem.data.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectScopedMemoryTest {

    @Test
    fun recordIsDeduplicatedByKey() {
        val r1 = ProjectScopedMemory.record("/p1", "k1", "arch", "a")
        val r2 = ProjectScopedMemory.record("/p1", "k1", "arch", "b")
        assertEquals(1, ProjectScopedMemory.get("/p1").size)
        assertEquals("a", r2!!.content)
    }

    @Test
    fun recordsAreScopedToProject() {
        ProjectScopedMemory.record("/p1", "k1", "arch", "a")
        ProjectScopedMemory.record("/p2", "k2", "arch", "b")
        assertEquals(1, ProjectScopedMemory.get("/p1").size)
        assertEquals(1, ProjectScopedMemory.get("/p2").size)
    }

    @Test
    fun forgetRemovesProjectMemory() {
        ProjectScopedMemory.record("/p1", "k1", "arch", "a")
        ProjectScopedMemory.forget("/p1")
        assertEquals(0, ProjectScopedMemory.get("/p1").size)
    }

    @Test
    fun exportJsonListsProjectRecords() {
        ProjectScopedMemory.record("/pX", "kX", "arch", "contentX")
        val json = ProjectScopedMemory.exportJson("/pX")
        assertTrue(json.contains("\"key\": \"kX\""))
        assertTrue(json.contains("\"content\": \"contentX\""))
    }

    @Test
    fun snapshotAndRestorePreserveRecords() {
        ProjectScopedMemory.record("/pY", "kY", "arch", "contentY")
        val snap = ProjectScopedMemory.snapshot()
        ProjectScopedMemory.forget("/pY")
        assertEquals(0, ProjectScopedMemory.get("/pY").size)
        ProjectScopedMemory.restore(snap)
        assertEquals(1, ProjectScopedMemory.get("/pY").size)
    }
}
