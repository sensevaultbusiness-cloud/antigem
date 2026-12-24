package ai.antigem.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class DownloadManagerTest {

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins ->
            val buf = ByteArray(8192)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { String.format("%02x", it.toInt() and 0xff) }
    }

    @Test
    fun stageAndVerifyDigests() {
        val task = DownloadManager.DownloadTask("pkg", listOf(DownloadManager.DownloadFile("a.txt")))
        val stageDir = DownloadManager.stage(task, File("build/tmp/dm-test"))
        assertTrue(File(stageDir, "a.txt").exists())
        val f = File(stageDir, "a.txt")
        val good = DownloadManager.DownloadTask("pkg", listOf(DownloadManager.DownloadFile("a.txt", sha256(f))))
        assertEquals(emptyList<String>(), DownloadManager.verifyDigests(good, stageDir))
        val bad = DownloadManager.DownloadTask("pkg", listOf(DownloadManager.DownloadFile("a.txt", "deadbeef")))
        assertEquals(listOf("a.txt"), DownloadManager.verifyDigests(bad, stageDir))
    }

    @Test
    fun verifyDigestsReportsMissingFiles() {
        val task = DownloadManager.DownloadTask("pkgMissing", listOf(DownloadManager.DownloadFile("missing.txt")))
        val stageDir = DownloadManager.stage(task)
        val failed = DownloadManager.verifyDigests(task, stageDir)
        assertEquals(listOf("missing.txt"), failed)
    }

    @Test
    fun promoteMovesStagedFileToTarget() {
        val task = DownloadManager.DownloadTask("pkgPromote", listOf(DownloadManager.DownloadFile("a.txt")))
        val stageDir = DownloadManager.stage(task)
        val target = File("build/tmp/dm-promote-target/a.txt")
        target.parentFile.mkdirs()
        DownloadManager.promote(stageDir, target)
        assertTrue(target.exists())
    }

    @Test
    fun installIsIdempotent() {
        val task = DownloadManager.DownloadTask("pkg", listOf(DownloadManager.DownloadFile("a.txt")))
        val stageDir = DownloadManager.stage(task)
        assertTrue(DownloadManager.install(task, stageDir, null))
        assertTrue(DownloadManager.install(task, stageDir, null))
    }

    @Test
    fun cancelRemovesStaging() {
        val task = DownloadManager.DownloadTask("pkgX", listOf(DownloadManager.DownloadFile("a.txt")))
        val root = File("build/tmp/dm-cancel")
        val stageDir = DownloadManager.stage(task, root)
        assertTrue(stageDir.exists())
        DownloadManager.cancel(task, root)
        assertFalse(stageDir.exists())
    }
}
