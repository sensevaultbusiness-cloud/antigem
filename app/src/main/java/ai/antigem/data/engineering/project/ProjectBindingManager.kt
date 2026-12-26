package ai.antigem.data.engineering.project

import ai.antigem.data.engineering.model.EngineeringProjectProfile
import ai.antigem.data.engineering.store.EngineeringStore
import java.io.File
import java.security.MessageDigest

/**
 * Binds a project profile to its spec snapshot, source workspace and output destination (spec §5, §50): the profile
 * records what was staged — never a guessed `/storage/emulated/0/…` path or a raw `content://` URI as the worker's
 * path — and [revalidate] re-checks every binding before a run starts, so a moved/deleted/changed/revoked input asks
 * for re-selection instead of failing silently (§5.3, §50.2). Source originals are never touched by this manager.
 */
class ProjectBindingManager(private val store: EngineeringStore, private val workspaceRoot: File) {

    // ------------------------------------------------------------------ binding (after staging)

    /** Records a freshly staged spec snapshot into the profile as a new immutable revision (§5.3: never silent). */
    fun bindSpecSnapshot(projectId: String, manifest: ImportManifest, uri: String, displayName: String,
                         mimeType: String, grantPersisted: Boolean): EngineeringProjectProfile? =
        store.updateProfiles { doc ->
            val p = doc.profiles.firstOrNull { it.projectId == projectId } ?: return@updateProfiles doc
            val next = p.copy(
                specDocument = p.specDocument.copy(
                    uri = uri, displayName = displayName, mimeType = mimeType,
                    sizeBytes = manifest.bytes, importedPath = manifest.importedPath,
                    sha256 = manifest.sha256, revision = p.specDocument.revision + 1,
                    lastReadAt = manifest.importedAt, grantPersisted = grantPersisted),
                updatedAt = System.currentTimeMillis(), profileRevision = p.profileRevision + 1)
            doc.copy(profiles = doc.profiles.map { if (it.projectId == projectId) next else it })
        }.profiles.firstOrNull { it.projectId == projectId }

    /** Records the staged source workspace (archive, folder copy or existing workspace) with its provenance. */
    fun bindSourceWorkspace(projectId: String, workspacePath: String, archiveSha256: String,
                           sourceKind: String, submoduleState: String, gitlinkProvenance: Map<String, String> = emptyMap()): EngineeringProjectProfile? =
        store.updateProfiles { doc ->
            val p = doc.profiles.firstOrNull { it.projectId == projectId } ?: return@updateProfiles doc
            val next = p.copy(
                source = p.source.copy(kind = sourceKind, workspacePath = workspacePath, archiveSha256 = archiveSha256,
                    submoduleState = submoduleState, gitlinkProvenance = gitlinkProvenance),
                updatedAt = System.currentTimeMillis(), profileRevision = p.profileRevision + 1)
            doc.copy(profiles = doc.profiles.map { if (it.projectId == projectId) next else it })
        }.profiles.firstOrNull { it.projectId == projectId }

    // ------------------------------------------------------------------ revalidation (before every run)

    sealed class BindingCheck {
        object Ok : BindingCheck()
        /** The staged copy differs from what the profile pinned: offer a new revision, never swap silently (§5.3). */
        data class SpecChanged(val expected: String, val actual: String) : BindingCheck()
        data class SpecMissing(val path: String) : BindingCheck()
        data class SourceMissing(val path: String) : BindingCheck()
        data class WorkspaceMissing(val path: String) : BindingCheck()
        data class OutputUnwritable(val reason: String) : BindingCheck()
        /** §50.2: the grant could not be persisted; ask for re-selection after restart rather than pretending access. */
        data class SourceAccessNotPersistent(val uri: String) : BindingCheck()
    }

    fun revalidate(profile: EngineeringProjectProfile): List<BindingCheck> {
        val checks = ArrayList<BindingCheck>()
        val spec = profile.specDocument
        if (spec.importedPath.isBlank()) {
            checks += BindingCheck.SpecMissing("(no staged specification)")
        } else {
            val f = File(spec.importedPath)
            when {
                !f.exists() -> checks += BindingCheck.SpecMissing(spec.importedPath)
                sha256(f) != spec.sha256 -> checks += BindingCheck.SpecChanged(spec.sha256, sha256(f))
            }
        }
        if (profile.source.kind != ai.antigem.data.engineering.model.SourceKind.SPEC_ONLY_NEW_PROJECT) {
            if (profile.source.workspacePath.isBlank() || !File(profile.source.workspacePath).isDirectory)
                checks += BindingCheck.WorkspaceMissing(profile.source.workspacePath.ifBlank { "(no workspace bound)" })
        }
        if (spec.uri.isNotBlank() && !spec.grantPersisted)
            checks += BindingCheck.SourceAccessNotPersistent(spec.uri)
        return checks
    }

    // ------------------------------------------------------------------ worker paths (§50.3)

    /** The ordinary filesystem paths the Worker Model gets — a content:// URI here is a binding bug, caught loudly. */
    data class WorkerPaths(val specPath: String, val workspaceRoot: String)

    fun workerPaths(profile: EngineeringProjectProfile): Result<WorkerPaths> = runCatching {
        val spec = profile.specDocument.importedPath
        require(spec.isNotBlank() && !spec.startsWith("content://")) { "the staged spec path must be a real file, not $spec" }
        require(File(spec).isFile) { "staged spec is not readable: $spec" }
        val ws = profile.source.workspacePath
        require(ws.isBlank() || (!ws.startsWith("content://") && File(ws).isDirectory)) { "workspace path is not a readable directory: $ws" }
        WorkerPaths(specPath = spec, workspaceRoot = ws)
    }

    private fun sha256(f: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
