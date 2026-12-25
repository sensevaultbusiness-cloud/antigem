package ai.antigem.data.agent.claude

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Local provider registration (spec Feature G.7.1 / A.1 save & activate).
 *
 * Registered providers and the active provider id persist to the file attached with
 * [attach] (call once at startup), so a hub-added provider survives app restarts
 * (companion Flow 1 step 6). Without a file the registry is memory-only (tests).
 */
object LocalProviderRegistry {

    @Serializable
    private data class RegistryState(
        val providers: List<ClaudeProvider> = emptyList(),
        val activeId: String = ""
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val map = HashMap<String, ClaudeProvider>()
    private var activeId: String? = null
    private var store: File? = null

    /** Attaches the JSON file the registry persists to and loads any saved records. */
    fun attach(file: File) {
        store = file
        map.clear()
        activeId = null
        runCatching {
            if (file.exists()) {
                val state = json.decodeFromString(RegistryState.serializer(), file.readText())
                state.providers.forEach { p -> map[p.id.ifBlank { p.name }] = p }
                activeId = state.activeId.takeIf { it.isNotBlank() }
            }
        }
    }

    /** The file the registry persists to, when attached. */
    fun attachedFile(): File? = store

    /** Detaches the persistence file and clears the in-memory registry (tests). */
    fun detach() {
        store = null
        map.clear()
        activeId = null
    }

    fun register(provider: ClaudeProvider) {
        map[provider.id.ifBlank { provider.name }] = provider
        persist()
    }

    fun get(id: String): ClaudeProvider? = map[id]

    fun list(): List<ClaudeProvider> = map.values.toList()

    /** The activated provider, if any (the hub flow's last activated provider). */
    fun active(): ClaudeProvider? = activeId?.let { map[it] }

    /** The activated provider id, if any. */
    fun activeProviderId(): String? = activeId

    /** Activates a registered provider: records the choice persistently; false when it is not registered. */
    fun activate(id: String): Boolean {
        val p = get(id) ?: return false
        activeId = p.id.ifBlank { p.name }
        persist()
        return true
    }

    fun deactivate(id: String) {
        map.remove(id)
        if (activeId == id) activeId = null
        persist()
    }

    private fun persist() {
        val f = store ?: return
        runCatching {
            f.parentFile?.mkdirs()
            val state = RegistryState(providers = map.values.toList(), activeId = activeId ?: "")
            f.writeText(json.encodeToString(RegistryState.serializer(), state))
        }
    }
}
