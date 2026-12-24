package ai.antigem.data.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectMemoryInspectorTest {

    @Test
    fun inspectExportAndDelete() {
        val p = "/proj"
        ProjectScopedMemory.record(p, "k1", "decision", "use kotlin")
        val recs = ProjectMemoryInspector.inspect(p)
        assertEquals(1, recs.size)
        val json = ProjectMemoryInspector.export(p)
        assertTrue(json.contains("k1"))
        ProjectMemoryInspector.delete(p)
        assertEquals(0, ProjectMemoryInspector.inspect(p).size)
    }

    @Test
    fun snapshotRestore() {
        val p = "/proj2"
        ProjectScopedMemory.record(p, "k", "cat", "c")
        val snap = ProjectScopedMemory.snapshot()
        ProjectScopedMemory.forget(p)
        assertEquals(0, ProjectScopedMemory.get(p).size)
        ProjectScopedMemory.restore(snap)
        assertEquals(1, ProjectScopedMemory.get(p).size)
    }
}
