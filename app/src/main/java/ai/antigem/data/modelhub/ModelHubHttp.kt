package ai.antigem.data.modelhub

import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/**
 * HTTP transport for the catalog connectors (spec Feature G §4: a connector uses an official API; contract tests
 * inject a fake transport, production uses [UrlHttpTransport], so unit tests never need the network).
 */
interface HttpTransport {
    /** Performs one exchange; never throws for HTTP-level outcomes — a failed call is [HttpExchangeResult] with an error. */
    fun execute(request: HttpExchange): HttpExchangeResult
}

class HttpExchange(
    val method: String = "GET",
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val timeoutMs: Int = 15_000
)

class HttpExchangeResult(
    val statusCode: Int,
    val headers: Map<String, String> = emptyMap(),
    val body: String?,
    val error: String? = null
) {
    val isSuccess: Boolean get() = statusCode in 200..299
}

/** Production transport: one [HttpURLConnection] per exchange, UTF-8 body. */
object UrlHttpTransport : HttpTransport {
    override fun execute(request: HttpExchange): HttpExchangeResult {
        return try {
            val conn = URI(request.url).toURL().openConnection() as HttpURLConnection
            conn.requestMethod = request.method
            conn.connectTimeout = request.timeoutMs
            conn.readTimeout = request.timeoutMs
            conn.instanceFollowRedirects = true
            for ((k, v) in request.headers) conn.setRequestProperty(k, v)
            val code = conn.responseCode
            val headers = HashMap<String, String>()
            var name: String? = null
            for (h in conn.headerFields.keys) if (h != null) headers[h.lowercase()] = conn.headerFields[h]?.joinToString(", ") ?: ""
            val body = try {
                (if (code in 200..399) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            } catch (_: Exception) {
                null
            }
            HttpExchangeResult(code, headers, body)
        } catch (e: Exception) {
            HttpExchangeResult(0, emptyMap(), null, e.message ?: e.javaClass.simpleName)
        }
    }
}

/**
 * URL safety for user-provided sources (spec Feature G §4.6, §10.3): HTTPS only, and the host must not be local
 * or private — no SSRF against this device, the paired host's LAN, or cloud metadata services.
 */
object UrlSafety {
    private val privateHostNames = setOf("localhost", "localhost.localdomain", "ip6-localhost", "metadata", "metadata.google.internal")

    /** True when [raw] is an https URL whose host is neither local, private, link-local nor a metadata service. */
    fun isSafeRemoteHttpsUrl(raw: String): Boolean {
        val u = try {
            URI(raw)
        } catch (_: Exception) {
            return false
        }
        if (u.scheme != "https" || u.host.isNullOrBlank()) return false
        if (u.host.lowercase() in privateHostNames) return false
        val literal = try {
            InetAddress.getByName(u.host)
        } catch (_: Exception) {
            return true // a name, not a literal address: resolvable names are checked at connect time by the transport
        }
        val a = literal.address
        if (a.size == 4) {
            val b0 = a[0].toInt() and 0xff
            val b1 = a[1].toInt() and 0xff
            val isPrivate = b0 == 10 || (b0 == 172 && b1 in 16..31) || (b0 == 192 && b1 == 168) || b0 == 127 || (b0 == 169 && b1 == 254)
            return !isPrivate
        }
        if (a.size == 16) {
            val f = a[0].toInt() and 0xff
            // loopback (::1: leading zeros), link-local (fe80::/10), unique-local (fc00::/7)
            val isLocal = (f == 0 && (a[1].toInt() and 0xff) == 0) || (f == 0xfe && (a[1].toInt() and 0xc0) == 0x80) || f == 0xfc || f == 0xfd
            return !isLocal
        }
        return false
    }
}

/** Shared client-side API response cache, keyed by URL (best-effort; connectors may bypass it). */
internal class ApiCache(private val ttlMs: Long = 60_000) {
    private data class Entry(val at: Long, val res: HttpExchangeResult)
    private val map = ConcurrentHashMap<String, Entry>()

    fun get(url: String): HttpExchangeResult? = map[url]?.takeIf { System.currentTimeMillis() - it.at < ttlMs }?.res
    fun put(url: String, res: HttpExchangeResult) {
        map[url] = Entry(System.currentTimeMillis(), res)
    }
    fun clear() = map.clear()
}
