package ai.antigem.data.remote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AtomicFileWriteTest {

    private fun createTempDirectory(prefix: String): File {
        val dir = File(System.getProperty("java.io.tmpdir"), prefix + System.nanoTime())
        dir.mkdirs()
        return dir
    }

    @Test
    fun atomicWriteReplacesContent() {
        val dir = createTempDirectory("atomicwrite")
        val f = File(dir, "mcp_config.json")
        AtomicFileWrite.atomicWrite(f, "new-content".toByteArray())
        assertEquals("new-content", String(java.nio.file.Files.readAllBytes(f.toPath())))
    }

    @Test
    fun atomicWriteWithBackupKeepsPreviousVersion() {
        val dir = createTempDirectory("atomicwrite")
        val f = File(dir, "mcp_config.json")
        AtomicFileWrite.atomicWrite(f, "old-content".toByteArray())
        AtomicFileWrite.atomicWriteWithBackup(f, "new-content".toByteArray())
        assertEquals("new-content", String(java.nio.file.Files.readAllBytes(f.toPath())))
        val bak = File(dir, "mcp_config.json.bak")
        assertTrue(bak.isFile)
        assertEquals("old-content", String(java.nio.file.Files.readAllBytes(bak.toPath())))
    }
}
