package ai.antigem.data.mcp

/**
 * MCP transport/version interop policy (spec P11): the transports this build knows:
 * - stdio (always),
 * - http legacy compatibility (minimum 2025-11-25),
 * - streamable-http (minimum 2026-07-28; stateless + server/discover + Mcp-Method/Mcp-Name headers).
 * A client that declares an older version for a transport does not get that transport advertised
 * ("no unsupported transport is advertised"), and a required-but-unavailable transport fails negotiation.
 * Local transports additionally require a loopback origin and auth configuration.
 */
object McpTransportPolicy {

    const val STREAMABLE_HTTP = "streamable-http"
    const val LEGACY_HTTP = "http"
    const val STDIO = "stdio"

    const val STREAMABLE_HTTP_MIN = "2026-07-28"
    const val LEGACY_HTTP_MIN = "2025-11-25"

    private val MIN_VERSIONS = mapOf(
        STREAMABLE_HTTP to STREAMABLE_HTTP_MIN,
        LEGACY_HTTP to LEGACY_HTTP_MIN
    )

    /** Protocol version comparison for yyyymmdd-style versions ("2026-07-28"). */
    fun versionAtLeast(v: String, floor: String): Boolean {
        fun parse(s: String): List<Int> = s.split("-").map { it.toIntOrNull() ?: 0 }
        val a = parse(v); val b = parse(floor)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return true
    }

    fun minVersion(transport: String): String? = MIN_VERSIONS[transport]

    /** The versions a client declares per transport (transport -> version). */
    fun versionsOf(declared: List<String>, versions: Map<String, String>): Map<String, String> =
        declared.associate { it to (versions[it] ?: "1970-01-01") }

    /** Advertised transports: declared ones whose version meets the transport minimum. */
    fun advertised(declared: List<String>, versions: Map<String, String>): List<String> {
        val v = versionsOf(declared, versions)
        return declared.filter { t -> minVersion(t)?.let { minVersion(t)!! }?.let { min -> versionAtLeast(v[t] ?: "1970-01-01", min) } ?: true }
    }

    /** Negotiation: required transports must all be available in the client's declared set. */
    fun negotiate(required: List<String>, versions: Map<String, String>): Result<List<String>> {
        val avail = advertised(required, versions)
        if (avail.size < required.size)
            return Result.failure(IllegalStateException("required transports unavailable: ${required.filterNot { it in avail }}"))
        return Result.success(avail)
    }

    /** Local endpoint checks for stdio and the http-family transports. */
    fun localEndpointProblems(origin: String?, authConfigured: Boolean, transport: String): List<String> {
        val problems = ArrayList<String>()
        if (transport != STDIO && (origin == null || !isLoopback(origin)))
            problems += "local transport $transport requires a loopback origin (got ${origin ?: "null"})"
        if (!authConfigured)
            problems += "local transport $transport requires auth configuration"
        return problems
    }

    fun isLoopback(origin: String): Boolean =
        origin.startsWith("http://127.") || origin.startsWith("http://localhost") || origin.startsWith("http://[::1]")
}
