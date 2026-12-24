package ai.antigem.data.installer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class FileInstallEngineTest {

    private fun createTempDirectory(prefix: String): File {
        val dir = File(System.getProperty("java.io.tmpdir"), prefix + System.nanoTime())
        dir.mkdirs()
        return dir
    }

    private fun sha256(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins ->
            val buf = ByteArray(8192)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                d.update(buf, 0, n)
            }
        }
        return d.digest().joinToString("") { String.format("%02x", it) }
    }

    @Test
    fun installStagesVerifiesAndPromotes() {
        InstallStateStore.clear()
        val root = createTempDirectory("fileinstallroot")
        val src = File(root, "model-1.gguf")
        src.parentFile.mkdirs()
        src.writeText("model-bytes")
        val engine = FileInstallEngine(root)
        val r = engine.install("pkg-1", src.absolutePath, sha256(src))
        assertEquals("INSTALLED", r.status)
        assertNotNull(r.finalPath)
        assertTrue(File(r.finalPath!!).isFile)
        assertEquals(sha256(src), sha256(File(r.finalPath!!)))
    }

    @Test
    fun installWithWrongDigestFailsClosed() {
        InstallStateStore.clear()
        val root = createTempDirectory("fileinstallroot")
        val src = File(root, "model-2.gguf")
        src.parentFile.mkdirs()
        src.writeText("model-bytes")
        val engine = FileInstallEngine(root)
        val r = engine.install("pkg-2", src.absolutePath, "sha256:wrong")
        assertEquals("FAILED", r.status)
        assertNull(r.finalPath)
        assertNotNull(r.error)
    }

    @Test
    fun installIsIdempotent() {
        InstallStateStore.clear()
        val root = createTempDirectory("fileinstallroot")
        val src = File(root, "model-3.gguf")
        src.parentFile.mkdirs()
        src.writeText("model-bytes")
        val engine = FileInstallEngine(root)
        val first = engine.install("pkg-3", src.absolutePath, sha256(src))
        val second = engine.install("pkg-3", src.absolutePath, sha256(src))
        assertEquals(first, second)
    }

    @Test
    fun installWithMissingSourceFails() {
        InstallStateStore.clear()
        val root = createTempDirectory("fileinstallroot")
        val engine = FileInstallEngine(root)
        val r = engine.install("pkg-4", "/nonexistent/model.gguf", null)
        assertEquals("FAILED", r.status)
        assertNotNull(r.error)
    }
}
