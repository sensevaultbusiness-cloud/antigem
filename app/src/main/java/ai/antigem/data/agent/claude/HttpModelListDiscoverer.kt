package ai.antigem.data.agent.claude

import ai.antigem.data.modelhub.HttpExchange
import ai.antigem.data.modelhub.HttpExchangeResult
import ai.antigem.data.modelhub.HttpTransport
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

/** The model-list endpoint of a provider base URL: `<base>/v1/models` for the Anthropic API, `<base>/models` for the rest. */
fun modelListUrlFor(baseUrl: String): String {
    val base = baseUrl.trim().trimEnd('/')
    return if (base.endsWith("/v1")) base + "/models" else base + "/v1/models"
}

class HttpModelListDiscoverer(
    private val url: String,
    private val apiKey: String? = null,
    private val timeoutMs: Int = 10_000,
    /** Injectable transport for tests; null uses the production HTTP stack. */
    private val transport: HttpTransport? = null
) : ModelDiscoverer {

    override fun discover(provider: ClaudeProvider): List<WizardModelDiscovery> {
        val res = exchange(url, mapOf("Authorization" to "Bearer ${apiKey.orEmpty()}").filterValues { it.isNotEmpty() })
            ?: return emptyList()
        if (!res.isSuccess) return emptyList()
        return parseModelListResponse(res.body ?: "")
    }

    private fun exchange(url: String, headers: Map<String, String>): HttpExchangeResult? {
        transport?.let { return it.execute(HttpExchange(url = url, headers = headers, timeoutMs = timeoutMs)) }
        return try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            for ((k, v) in headers) conn.setRequestProperty(k, v)
            val code = conn.responseCode
            val body = try {
                (if (code in 200..399) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }
            } catch (_: Exception) {
                null
            }
            HttpExchangeResult(code, emptyMap(), body)
        } catch (e: Exception) {
            HttpExchangeResult(0, emptyMap(), null, e.message ?: e.javaClass.simpleName)
        }
    }
}

/**
 * Minimal safe request connection probe (spec Feature A.1.6): one GET to the provider's
 * model-list endpoint with a bounded timeout. Reachable-and-authorized = 2xx; wrong key or
 * unreachable endpoint = not 2xx; network failure = false. Nothing is sent but the probe.
 */
fun probeProviderEndpoint(provider: ClaudeProvider): Boolean {
    if (provider.base_url.isBlank()) return false
    return try {
        val url = modelListUrlFor(provider.base_url)
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 8_000
        when (provider.auth_mode) {
            "x-api-key" -> {
                provider.api_key?.let { conn.setRequestProperty("x-api-key", it) }
                conn.setRequestProperty("anthropic-version", "2023-06-01")
            }
            else -> provider.api_key?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
        }
        conn.responseCode in 200..299
    } catch (_: Exception) {
        false
    }
}
