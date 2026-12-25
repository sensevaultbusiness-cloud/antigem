package ai.antigem.data.agent.claude

import ai.antigem.data.security.CredentialVault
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
 *
 * Provider API keys are stored encrypted in the vault (spec Feature F): the file
 * holds a "vault:" reference, never a plaintext key.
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
                val text = file.readText()
                if (text.trimStart().startsWith("{")) {
                    val state = json.decodeFromString(RegistryState.serializer(), text)
                    state.providers.forEach { p -> map[p.id.ifBlank { p.name }] = decodeProvider(p) }
                    activeId = state.activeId.takeIf { it.isNotBlank() }
                    // one-time migration of legacy plaintext api keys (spec Feature F:
                    // verify each migrated secret can be retrieved before removing the plaintext)
                    val legacy = state.providers.firstOrNull { it.api_key != null && !it.api_key!!.startsWith("vault:") }
                    if (legacy != null) {
                        migrateProviderKey(legacy)
                        persist()
                    }
                } else {
                    // legacy "id=secret" export: the vault's one-time migration imports it
                    CredentialVault.migrateLegacyFile(file.absolutePath)
                }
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

    /** The activated provider, if any. */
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
            val state = RegistryState(providers = map.values.map { encodeProvider(it) }, activeId = activeId ?: "")
            f.writeText(json.encodeToString(RegistryState.serializer(), state))
        }
    }

    /** Encodes a provider for the file: a plaintext api key becomes a vault reference. */
    private fun encodeProvider(p: ClaudeProvider): ClaudeProvider {
        if (p.api_key == null || p.api_key.startsWith("vault:")) return p
        val vaultKey = vaultKeyOf(p)
        if (vaultKey.isBlank()) return p
        return p.copy(api_key = "vault:" + CredentialVault.encrypt(p.api_key))
    }

    /** Decodes a provider from the file: the vault reference is decrypted back to the plaintext in memory. */
    private fun decodeProvider(p: ClaudeProvider): ClaudeProvider {
        if (p.api_key == null || !p.api_key.startsWith("vault:")) return p
        val plain = CredentialVault.decrypt(p.api_key.removePrefix("vault:")) ?: return p
        return p.copy(api_key = plain)
    }

    private fun migrateProviderKey(p: ClaudeProvider) {
        val key = p.api_key ?: return
        val vaultKey = vaultKeyOf(p)
        if (vaultKey.isBlank()) {
            throw IllegalStateException("provider without id or name")
        }
        CredentialVault.store(vaultKey, key)
        // verify the migrated secret can be retrieved before removing the plaintext
        if (CredentialVault.load(vaultKey) != key) {
            throw IllegalStateException("migration verification failed for provider $vaultKey")
        }
    }

    private fun vaultKeyOf(p: ClaudeProvider): String = p.id.ifBlank { p.name }
}
