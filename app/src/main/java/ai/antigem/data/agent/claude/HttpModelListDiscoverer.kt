package ai.antigem.data.agent.claude

import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Live model-list discovery client (spec Feature A.1.5): fetches the
 * model list from a provider's model-list endpoint (Authorization:
 * Bearer when an API key is present) with a bounded timeout, and parses
 * the response into [WizardModelDiscovery] entries.
 */

/** Parses a model-list HTTP response body into WizardModelDiscovery entries. */
fun parseModelListResponse(raw: String): List<WizardModelDiscovery> {
    val ids = Regex("\"id\"\\s*:\\s*\"([^\"]+)\"").findAll(raw).map { it.groupValues[1] }.toList()
    if (ids.isEmpty()) return emptyList()
    return ids.map { id -> WizardModelDiscovery(modelId = id, name = id, available = true) }
}

class HttpModelListDiscoverer(
    private val url: String,
    private val apiKey: String? = null,
    private val timeoutMs: Int = 10000
) : ModelDiscoverer {

    override fun discover(provider: ClaudeProvider): List<WizardModelDiscovery> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        if (apiKey != null) {
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
        }
        val code = try {
            conn.responseCode
        } catch (e: Exception) {
            return emptyList()
        }
        if (code != 200) return emptyList()
        val raw = try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            return emptyList()
        }
        return parseModelListResponse(raw)
    }
}
