package ai.antigem.data.engineering

import ai.antigem.data.engineering.model.EngineeringProjectProfile
import ai.antigem.data.engineering.model.SourceKind
import ai.antigem.data.engineering.model.SubmoduleState
import ai.antigem.data.engineering.project.ArchiveSafetyValidator
import ai.antigem.data.engineering.project.ContentSource
import ai.antigem.data.engineering.project.ImportError
import ai.antigem.data.engineering.project.ProjectBindingManager
import ai.antigem.data.engineering.project.WorkspaceImportManager
import ai.antigem.data.engineering.store.EngineeringStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * P03 acceptance (spec §60): persisted bindings are recorded and revalidated (hash changes/moves detected), source
 * originals stay untouched, copy hashes match, safe extraction rejects traversal/symlink/bomb archives before any
 * entry is written, and the worker path is a real filesystem path — never a fabricated content:// mapping.
 */
class ProjectBindingTest {

    private class BytesSource(private val bytes: ByteArray, override val displayName: String = "in") : ContentSource {
        override fun open(): InputStream = ByteArrayInputStream(bytes)
    }

    private class FileSource(private val f: File) : ContentSource {
        override fun open(): InputStream = f.inputStream()
        override val displayName: String get() = f.name
    }

    private val dirs = mutableListOf<File>()
    private fun tempDir(): File = Files.createTempDirectory("eng-p3-").toFile().also { dirs += it }
    @org.junit.After fun cleanup() { dirs.forEach { it.deleteRecursively() }; dirs.clear() }

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            entries.forEach { (name, content) ->
                z.putNextEntry(ZipEntry(name))
                z.write(content.toByteArray())
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    // ---- the safety gate (validation happens before any extraction)

    @Test fun rejectsTraversalAbsoluteAndEmptySegmentNames() {
        val v = ArchiveSafetyValidator
        listOf("../../etc/passwd", "a/../../b", "/abs/path", "C:\\win", "a//b", "a/./b").forEach { name ->
            val verdict = v.validate(listOf(ArchiveSafetyValidator.Entry(name, isDirectory = false, uncompressedSize = 1, compressedSize = 1)))
            assertTrue("$name must be rejected", verdict is ArchiveSafetyValidator.Verdict.Unsafe)
        }
    }

    @Test fun rejectsSymlinkEntriesAndBombsAndCaps() {
        val v = ArchiveSafetyValidator
        assertTrue(v.validate(listOf(ArchiveSafetyValidator.Entry("link", false, 1, 1, unixMode = 0xA1FF))) is ArchiveSafetyValidator.Verdict.Unsafe)
        assertTrue("compressed past the exemption floor with a huge ratio is a bomb",
            v.validate(listOf(ArchiveSafetyValidator.Entry("bomb", false, uncompressedSize = 10_000_000, compressedSize = 4_096))) is ArchiveSafetyValidator.Verdict.Unsafe)
        assertTrue("tiny compressions are exempt from the ratio check (noise floor)",
            v.validate(listOf(ArchiveSafetyValidator.Entry("small", false, uncompressedSize = 10_000, compressedSize = 100))) is ArchiveSafetyValidator.Verdict.Ok)
        assertTrue(v.validate((0..21_000).map { ArchiveSafetyValidator.Entry("f$it", false, 1, 1) }, ArchiveSafetyValidator.Limits(maxEntries = 20_000)) is ArchiveSafetyValidator.Verdict.Unsafe)
        assertTrue(v.validate(listOf(ArchiveSafetyValidator.Entry("ok", false, 1, 1))) is ArchiveSafetyValidator.Verdict.Ok)
    }

    // ---- the importer (staging, hashing, atomic promotion, originals untouched)

    @Test fun importFileStreamsHashesAndPromotesAtomically() {
        val root = tempDir()
        val ws = File(root, "ws").apply { mkdirs() }
        val original = File(root, "Downloads-copy.md").apply { writeText("# spec v1") } // the user's original
        val m = WorkspaceImportManager(ws).importFile(FileSource(original), File(ws, "specs"), "spec.md").getOrThrow()
        assertTrue(File(m.importedPath).readText() == "# spec v1")
        assertTrue("hash matches the content", m.sha256 == sha256Of("# spec v1".toByteArray()))
        assertEquals("# spec v1".length.toLong(), m.bytes)
        assertTrue("the user's original is untouched", original.readText() == "# spec v1")
        assertTrue("no staging leftovers", File(ws, "specs").listFiles()!!.none { it.name.startsWith(".") })
    }

    @Test fun importZipExtractsSafelyAndRefusesOverwrite() {
        val root = tempDir()
        val ws = File(root, "ws").apply { mkdirs() }
        val manager = WorkspaceImportManager(ws)
        val bytes = zip("a.txt" to "A", "sub/b.txt" to "B")
        val m = manager.importZip(BytesSource(bytes), ws, "project-x").getOrThrow()
        // the manifest describes the staged archive; the extracted tree is the workspace artifact
        assertEquals(bytes.size.toLong(), m.bytes)
        val tree = File(ws, "project-x")
        assertEquals("A", File(tree, "a.txt").readText())
        assertEquals("B", File(tree, "sub/b.txt").readText())
        // a second import into the same tree without overwrite=true is refused
        val second = manager.importZip(BytesSource(bytes), ws, "project-x")
        assertTrue(second.exceptionOrNull() is ImportError.DestinationExists)
        // and with overwrite=true it replaces cleanly
        manager.importZip(BytesSource(zip("c.txt" to "C")), ws, "project-x", overwrite = true).getOrThrow()
        assertEquals("C", File(tree, "c.txt").readText())
    }

    @Test fun importZipRejectsTraversalBeforeExtraction() {
        val root = tempDir()
        val ws = File(root, "ws").apply { mkdirs() }
        val evil = zip("ok.txt" to "fine", "../evil.txt" to "escaped")
        val result = WorkspaceImportManager(ws).importZip(BytesSource(evil), ws, "evil")
        assertTrue(result.exceptionOrNull() is ImportError.UnsafeArchive)
        assertTrue("nothing extracted", File(ws, "evil").exists().not())
        assertTrue("no staging leftovers", ws.listFiles()!!.none { it.name.contains("staging") })
    }

    @Test fun importZipStopsAtEntryCapBeforeWriting() {
        val root = tempDir()
        val ws = File(root, "ws").apply { mkdirs() }
        val many = (0..50).joinToString("") { "entry$it," }
        val big = zip(*Array(25) { i -> "f$i.txt" to many })
        val result = WorkspaceImportManager(ws).importZip(BytesSource(big), ws, "capped",
            ArchiveSafetyValidator.Limits(maxEntries = 3))
        assertTrue(result.exceptionOrNull() is ImportError.UnsafeArchive)
        assertTrue(File(ws, "capped").exists().not())
    }

    // ---- binding + revalidation (the §50.2/§50.3 contract)

    private fun storeWithProfile(root: File): Pair<EngineeringStore, EngineeringProjectProfile> {
        val store = EngineeringStore.open(File(root, "store"))
        store.upsertProfile(EngineeringProjectProfile(projectId = "p-9", title = "Expense Tracker"))
        return store to store.profile("p-9")!!
    }

    @Test fun bindSpecSnapshotPinsHashAndRevisionAndDetectsLaterChange() {
        val root = tempDir()
        val (store, _) = storeWithProfile(root)
        val ws = File(root, "ws").apply { mkdirs() }
        val original = File(root, "spec.md").apply { writeText("revision one") }
        val manifest = WorkspaceImportManager(ws).importFile(FileSource(original), File(ws, "specs"), "spec.md").getOrThrow()
        val binding = ProjectBindingManager(store, ws)
        // bind a workspace too, so revalidation has the complete binding to check
        binding.bindSourceWorkspace("p-9", File(ws, "project").apply { mkdirs() }.absolutePath, "ab12",
            SourceKind.EXISTING_WORKSPACE, SubmoduleState.SUBMODULES_INITIALIZED)
        val bound = binding.bindSpecSnapshot("p-9", manifest, "content://spec", "spec.md", "text/markdown", grantPersisted = true)!!
        assertEquals(1, bound.specDocument.revision)
        assertEquals(manifest.sha256, bound.specDocument.sha256)
        // revalidation passes while the staged copy is intact…
        assertTrue("expected a clean revalidation, got ${binding.revalidate(bound)}", binding.revalidate(bound).isEmpty())
        // …and flags the exact drift when the staged copy changes (§5.3: never silently adopted)
        File(manifest.importedPath).writeText("revision two")
        val checks = binding.revalidate(store.profile("p-9")!!)
        assertTrue(checks.any { it is ProjectBindingManager.BindingCheck.SpecChanged })
    }

    @Test fun revalidationFlagsMissingWorkspaceAndNonPersistentGrants() {
        val root = tempDir()
        val (store, profile) = storeWithProfile(root)
        val binding = ProjectBindingManager(store, File(root, "ws"))
        val checks = binding.revalidate(profile)
        assertTrue(checks.any { it is ProjectBindingManager.BindingCheck.SpecMissing })
        assertTrue(checks.any { it is ProjectBindingManager.BindingCheck.WorkspaceMissing })
        // §50.2: a non-persistent grant is reported, not assumed
        val withUri = profile.copy(specDocument = profile.specDocument.copy(uri = "content://x", grantPersisted = false))
        assertTrue(binding.revalidate(withUri).any { it is ProjectBindingManager.BindingCheck.SourceAccessNotPersistent })
    }

    @Test fun workerPathsAreRealPathsNeverContentUris() {
        val root = tempDir()
        val (store, profile) = storeWithProfile(root)
        val ws = File(root, "ws").apply { mkdirs() }
        val spec = File(ws, "spec.md").apply { writeText("spec") }
        val m = WorkspaceImportManager(ws).importFile(FileSource(spec), File(ws, "specs"), "spec.md").getOrThrow()
        val binding = ProjectBindingManager(store, ws)
        binding.bindSpecSnapshot("p-9", m, "content://spec", "spec.md", "text/markdown", grantPersisted = true)
        binding.bindSourceWorkspace("p-9", File(ws, "project").apply { mkdirs() }.absolutePath, "ab12",
            SourceKind.ZIP_ARCHIVE, SubmoduleState.SUBMODULES_INITIALIZED)
        val paths = binding.workerPaths(store.profile("p-9")!!).getOrThrow()
        assertTrue(paths.specPath.endsWith("spec.md"))
        assertTrue(paths.workspaceRoot.endsWith("project"))
        // a content:// path in the binding is a binding bug: it must fail loudly, not reach the worker
        val broken = store.profile("p-9")!!.copy(specDocument = store.profile("p-9")!!.specDocument.copy(importedPath = "content://oops"))
        assertTrue(binding.workerPaths(broken).isFailure)
    }

    private fun sha256Of(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
