package ai.antigem.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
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

    private fun sha256(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { String.format("%02x", it.toInt() and 0xff) }
    }

    /** A download transport that serves [body]; [supportsRange] decides whether it answers 206 to a Range. */
    private class FakeDownloadTransport(private val body: ByteArray, private val supportsRange: Boolean) : DownloadManager.DownloadTransport {
        val opens = mutableListOf<Long>()
        override fun open(url: String, offset: Long, headers: Map<String, String>): DownloadManager.DownloadResponse? {
            opens.add(offset)
            if (supportsRange && offset in 1..body.size.toLong()) {
                val rest = body.sliceArray(offset.toInt() until body.size)
                return DownloadManager.DownloadResponse(206, ByteArrayInputStream(rest), rest.size.toLong())
            }
            return DownloadManager.DownloadResponse(200, ByteArrayInputStream(body.copyOf()), body.size.toLong())
        }
    }

    /** A staging dir without stage()'s placeholder files: download() creates only .part files. */
    private fun freshStage(root: String, pkg: String): File {
        val dir = File("build/tmp/$root/$pkg")
        dir.deleteRecursively()
        dir.mkdirs()
        return dir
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
        DownloadManager.stage(task, root)
        DownloadManager.cancel(task, root)
        assertFalse(root.exists())
    }

    @Test
    fun downloadStreamsPartVerifiesAndPromotesAtomically() {
        val body = "model weights, tiny but real".toByteArray()
        val task = DownloadManager.DownloadTask(
            "pkgDl",
            listOf(DownloadManager.DownloadFile("m.gguf", sha256(body), url = "https://example.com/m.gguf", sizeBytes = body.size.toLong()))
        )
        val stageDir = freshStage("dm-dl", "pkgDl")
        val results = DownloadManager.download(task, stageDir, FakeDownloadTransport(body, supportsRange = true))
        assertEquals(1, results.size)
        assertTrue(results[0].ok)
        assertEquals(sha256(body), results[0].sha256)
        assertFalse(results[0].resumed)
        val staged = File(stageDir, "m.gguf")
        assertTrue(staged.exists())
        assertEquals(body.size.toLong(), staged.length())
        assertFalse("the .part file is gone after the atomic promote", File(stageDir, "m.gguf.part").exists())
    }

    @Test
    fun downloadResumesFromPartWhenServerSupportsRange() {
        val body = "0123456789abcdef".toByteArray()
        val task = DownloadManager.DownloadTask(
            "pkgResume",
            listOf(DownloadManager.DownloadFile("r.gguf", sha256(body), url = "https://example.com/r.gguf", sizeBytes = body.size.toLong()))
        )
        val stageDir = freshStage("dm-resume", "pkgResume")
        // an interrupted download left the first 8 bytes staged in the .part file
        File(stageDir, "r.gguf.part").writeBytes(body.copyOf(8))
        val transport = FakeDownloadTransport(body, supportsRange = true)
        val results = DownloadManager.download(task, stageDir, transport)
        assertTrue(results[0].ok)
        assertTrue("the server's 206 answer resumed the .part file", results[0].resumed)
        assertEquals(listOf(8L), transport.opens) // one open, from the existing offset
        assertEquals(body.size.toLong(), File(stageDir, "r.gguf").length())
        assertEquals(sha256(body), sha256(File(stageDir, "r.gguf")))
    }

    @Test
    fun downloadRestartsTheFileWhenServerIgnoresRange() {
        val body = "0123456789abcdef".toByteArray()
        val task = DownloadManager.DownloadTask(
            "pkgRestart",
            listOf(DownloadManager.DownloadFile("s.gguf", sha256(body), url = "https://example.com/s.gguf", sizeBytes = body.size.toLong()))
        )
        val stageDir = freshStage("dm-restart", "pkgRestart")
        File(stageDir, "s.gguf.part").writeBytes("garbage!".toByteArray()) // 8 stale bytes must not survive
        val transport = FakeDownloadTransport(body, supportsRange = false)
        val results = DownloadManager.download(task, stageDir, transport)
        assertTrue(results[0].ok)
        assertFalse(results[0].resumed)
        assertEquals(listOf(8L, 0L), transport.opens) // resume probe first, then a clean restart
        assertEquals(sha256(body), sha256(File(stageDir, "s.gguf")))
    }

    @Test
    fun downloadRejectsChecksumMismatch() {
        val body = "weights".toByteArray()
        val task = DownloadManager.DownloadTask(
            "pkgBad",
            listOf(DownloadManager.DownloadFile("b.gguf", "deadbeef", url = "https://example.com/b.gguf"))
        )
        val stageDir = freshStage("dm-bad", "pkgBad")
        val results = DownloadManager.download(task, stageDir, FakeDownloadTransport(body, supportsRange = false))
        assertFalse(results[0].ok)
        assertEquals("checksum mismatch", results[0].error)
        assertFalse("a failed file is not promoted", File(stageDir, "b.gguf").exists())
        assertTrue("the failed .part stays for a resume retry", File(stageDir, "b.gguf.part").exists())
    }

    @Test
    fun downloadWithoutUrlReportsStagingOnly() {
        val task = DownloadManager.DownloadTask("pkgLocal", listOf(DownloadManager.DownloadFile("local.txt")))
        val stageDir = DownloadManager.stage(task)
        val results = DownloadManager.download(task, stageDir, FakeDownloadTransport(ByteArray(0), supportsRange = false))
        assertTrue(results[0].ok) // staged local file, no remote transfer
        // the locally computed hash of the (empty) staged file, per spec §9.11
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", results[0].sha256)
    }

    @Test
    fun rollbackDeletesThePromotedFilesOfThePackage() {
        val task = DownloadManager.DownloadTask("pkgRoll", listOf(DownloadManager.DownloadFile("x.txt")))
        val stageDir = DownloadManager.stage(task)
        val targetRoot = File("build/tmp/dm-rollback-target")
        targetRoot.deleteRecursively()
        targetRoot.mkdirs()
        DownloadManager.install(task, stageDir, targetRoot)
        DownloadManager.promote(stageDir, File(targetRoot, "x.txt"))
        assertTrue(File(targetRoot, "x.txt").exists())
        DownloadManager.rollback("pkgRoll", targetRoot)
        assertFalse("rollback deletes the promoted file", File(targetRoot, "x.txt").exists())
    }

    @Test
    fun progressPersistsAcrossAttach() {
        val f = File.createTempFile("dm-progress", ".json")
        DownloadManager.progressStore.attach(f)
        DownloadManager.recordProgress(DownloadManager.ProgressEntry("pkgP", 100L, 200L, canceled = false))
        // simulate a process restart: reattaching reloads the persisted entries (spec §9.9)
        DownloadManager.progressStore.attach(f)
        val e = DownloadManager.getProgress("pkgP")
        assertNotNull(e)
        assertEquals(100L, e!!.downloaded)
        assertEquals(200L, e.total)
        assertFalse(e.canceled)
        DownloadManager.progressStore.clear()
        DownloadManager.progressStore.attach(f)
        assertNull(DownloadManager.getProgress("pkgP"))
    }
}
