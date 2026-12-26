package ai.antigem.data.engineering.store

import ai.antigem.data.engineering.model.ENGINEERING_SCHEMA_VERSION
import ai.antigem.data.engineering.model.EngineeringApprovalDocument
import ai.antigem.data.engineering.model.EngineeringObservationDocument
import ai.antigem.data.engineering.model.EngineeringProfileDocument
import ai.antigem.data.engineering.model.EngineeringProjectProfile
import ai.antigem.data.engineering.model.EngineeringRun
import ai.antigem.data.engineering.model.EngineeringRunDocument
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileOutputStream

/**
 * The Engineering Assistant's durable store (spec §14.1, §20.4, §58): versioned JSON documents on the app's private
 * filesystem, written atomically (temp file + fsync + rename, the same discipline as the existing queue/chat stores).
 * One run's phases, requirements, evidence and review attempts share one document, so a phase transition and its
 * requirement updates commit together.
 *
 * Migration policy (§58): additive only. A document whose `schema_version` is **newer than we understand** (or whose
 * JSON is corrupt) is **quarantined, never erased**: its bytes stay on disk untouched, the namespace reports empty
 * in memory, and writes to it are refused. A **missing** document is simply empty. Unknown JSON keys inside a readable
 * document are ignored (forward compatibility), so a future version may add fields without breaking this one.
 *
 * Pure JVM on purpose: transaction/recovery behavior is unit-testable on any host with zero Android dependencies.
 */
class EngineeringStore private constructor(val dir: File) {

    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val quarantinedNamespaces = mutableSetOf<String>()

    /** Namespaces whose on-disk document is unreadable or from a newer schema: preserved untouched, writes refused. */
    val quarantined: List<String> get() = synchronized(lock) { quarantinedNamespaces.toList() }

    // ------------------------------------------------------------------ profiles & model policies

    fun loadProfiles(): EngineeringProfileDocument =
        loadOrDefault(PROFILES, EngineeringProfileDocument.serializer(), EngineeringProfileDocument())

    fun saveProfiles(doc: EngineeringProfileDocument) = save(PROFILES, doc, EngineeringProfileDocument.serializer())

    fun upsertProfile(profile: EngineeringProjectProfile) = updateProfiles { current ->
        val list = current.profiles.filterNot { it.projectId == profile.projectId } + profile
        current.copy(profiles = list.sortedBy { it.title })
    }

    fun profile(projectId: String): EngineeringProjectProfile? = loadProfiles().profiles.firstOrNull { it.projectId == projectId }

    fun updateProfiles(mutate: (EngineeringProfileDocument) -> EngineeringProfileDocument): EngineeringProfileDocument =
        synchronized(lock) {
            val next = mutate(loadProfiles())
            saveProfiles(next)
            next
        }

    // ------------------------------------------------------------------ runs

    fun loadRun(runId: String): EngineeringRunDocument? {
        val name = RUN_PREFIX + safeName(runId) + ".json"
        if (name in quarantined) return null
        return loadOrNull(name, EngineeringRunDocument.serializer())
    }

    fun listRuns(): List<EngineeringRun> = synchronized(lock) {
        runFiles().mapNotNull { name ->
            if (name in quarantined) return@mapNotNull null
            loadOrNull(name, EngineeringRunDocument.serializer())?.run
        }.sortedBy { it.startedAt }
    }

    fun saveRun(doc: EngineeringRunDocument) {
        val name = RUN_PREFIX + safeName(doc.run.runId) + ".json"
        save(name, doc, EngineeringRunDocument.serializer())
    }

    /** Read-modify-write under the store lock: a phase transition and its requirement updates commit together.
     *  Returns null when the run does not exist (create it with [saveRun] first) or its namespace is quarantined. */
    fun updateRun(runId: String, mutate: (EngineeringRunDocument) -> EngineeringRunDocument): EngineeringRunDocument? =
        synchronized(lock) {
            val name = RUN_PREFIX + safeName(runId) + ".json"
            if (name in quarantined) return null
            val current = loadOrNull(name, EngineeringRunDocument.serializer()) ?: return null
            val next = mutate(current)
            save(name, next, EngineeringRunDocument.serializer())
            next
        }

    // ------------------------------------------------------------------ observations & approvals

    fun loadObservations(): EngineeringObservationDocument =
        loadOrDefault(OBSERVATIONS, EngineeringObservationDocument.serializer(), EngineeringObservationDocument())

    fun saveObservations(doc: EngineeringObservationDocument) =
        save(OBSERVATIONS, doc, EngineeringObservationDocument.serializer())

    fun loadApprovals(): EngineeringApprovalDocument =
        loadOrDefault(APPROVALS, EngineeringApprovalDocument.serializer(), EngineeringApprovalDocument())

    fun saveApprovals(doc: EngineeringApprovalDocument) =
        save(APPROVALS, doc, EngineeringApprovalDocument.serializer())

    fun updateApprovals(mutate: (EngineeringApprovalDocument) -> EngineeringApprovalDocument): EngineeringApprovalDocument =
        synchronized(lock) {
            val next = mutate(loadApprovals())
            saveApprovals(next)
            next
        }

    // ------------------------------------------------------------------ internals

    private fun runFiles(): List<String> =
        dir.listFiles()?.filter { it.isFile && it.name.startsWith(RUN_PREFIX) && it.name.endsWith(".json") }?.map { it.name } ?: emptyList()

    /** Decodes a namespace document; null for a missing file or a quarantined (unreadable/too-new) one. */
    private fun <T : Any> loadOrNull(name: String, serializer: KSerializer<T>): T? = synchronized(lock) {
        val file = File(dir, name)
        if (!file.exists()) return null
        val text = try {
            file.readText()
        } catch (_: Exception) {
            quarantine(name, "unreadable"); return null
        }
        // a document from a NEWER schema must not be decoded and silently rewritten by this older version (§58):
        // quarantine it, keep its bytes, refuse writes to the namespace.
        val version = try {
            json.parseToJsonElement(text).jsonObject["schema_version"]?.jsonPrimitive?.intOrNull
        } catch (_: Exception) {
            quarantine(name, "corrupt"); return null
        }
        if (version != null && version > ENGINEERING_SCHEMA_VERSION) {
            quarantine(name, "schema v$version newer than supported v$ENGINEERING_SCHEMA_VERSION"); return null
        }
        try {
            json.decodeFromString(serializer, text)
        } catch (_: Exception) {
            quarantine(name, "corrupt"); null
        }
    }

    private fun <T : Any> loadOrDefault(name: String, serializer: KSerializer<T>, fallback: T): T =
        loadOrNull(name, serializer) ?: fallback

    private fun <T> save(name: String, doc: T, serializer: KSerializer<T>) {
        if (name in quarantinedNamespaces) throw IllegalStateException(
            "engineering store namespace '$name' is quarantined (newer schema or corrupt); refusing to overwrite the preserved document")
        val payload = json.encodeToString(serializer, doc)
        val target = File(dir, name)
        val tmp = File(dir, ".$name.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(payload.toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(target)) { // fall back to copy+delete when rename is not atomic on this filesystem
            target.delete()
            if (!tmp.renameTo(target)) throw java.io.IOException("cannot persist engineering store namespace '$name'")
        }
    }

    private fun quarantine(name: String, why: String) {
        if (quarantinedNamespaces.add(name)) lastQuarantineReason = "'$name': $why"
    }

    /** Last quarantine reason (diagnostics; the preserved file itself is the evidence). */
    var lastQuarantineReason: String? = null
        private set

    /** Eager startup scan: marks unreadable/corrupt/too-new documents so they are never silently rewritten (§58). */
    private fun scanAndQuarantine() {
        val names = mutableListOf(PROFILES, OBSERVATIONS, APPROVALS)
        names += runFiles()
        for (name in names) {
            val file = File(dir, name)
            if (!file.exists()) continue
            val text = try {
                file.readText()
            } catch (_: Exception) {
                quarantine(name, "unreadable"); continue
            }
            val version = try {
                json.parseToJsonElement(text).jsonObject["schema_version"]?.jsonPrimitive?.intOrNull
            } catch (_: Exception) {
                quarantine(name, "corrupt"); continue
            }
            if (version != null && version > ENGINEERING_SCHEMA_VERSION) quarantine(name, "schema v$version newer than supported v$ENGINEERING_SCHEMA_VERSION")
        }
    }

    private fun safeName(id: String): String =
        if (id.all { it.isLetterOrDigit() || it == '-' || it == '_' }) id else id.hashCode().toUInt().toString(16)

    companion object {
        private const val PROFILES = "profiles.json"
        private const val OBSERVATIONS = "observations.json"
        private const val APPROVALS = "approvals.json"
        private const val RUN_PREFIX = "run-"

        fun open(dir: File): EngineeringStore {
            dir.mkdirs()
            require(dir.isDirectory) { "engineering store directory unusable: $dir" }
            val s = EngineeringStore(dir)
            s.scanAndQuarantine() // eager: the UI can show unreadable namespaces before touching them
            return s
        }

        // ------------------------------------------------------------------ app-level default

        @Volatile private var defaultStore: EngineeringStore? = null

        /** Wires the app-level store (call once from application startup, the existing attach() convention). */
        fun attach(dir: File): EngineeringStore { defaultStore = open(dir); return defaultStore!! }

        /** The app-level store; throws when not attached — a half-wired consumer must fail loudly, not silently no-op. */
        fun attached(): EngineeringStore = defaultStore ?: error("EngineeringStore not attached; call attach(filesDir/engineering) at startup")
    }
}
