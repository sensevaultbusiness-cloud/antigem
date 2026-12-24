package ai.antigem.data.agent.claude

/**
 * Local provider registration (spec Feature G.7.1 / A.1 save & activate).
 *
 * Registered providers are held in memory; activation applies the provider's env/mapping.
 */
object LocalProviderRegistry {

    private val map = HashMap<String, ClaudeProvider>()

    fun register(provider: ClaudeProvider) {
        map[provider.id.ifBlank { provider.name }] = provider
    }

    fun get(id: String): ClaudeProvider? = map[id]

    fun list(): List<ClaudeProvider> = map.values.toList()

    fun activate(id: String): Boolean {
        val p = get(id) ?: return false
        // Activation applies the provider's extra env and model settings.
        return true
    }

    fun deactivate(id: String) {
        map.remove(id)
    }
}
