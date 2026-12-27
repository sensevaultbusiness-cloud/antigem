package ai.antigem.data.mcp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P11 acceptance (spec P11): streamable-http needs >= 2026-07-28, legacy http >= 2025-11-25,
 * stdio always; unsupported transports are never advertised; required-but-unavailable fails;
 * local endpoints require a loopback origin and auth.
 */
class McpTransportPolicyTest {

    @Test fun versionOrdering() {
        assertTrue(McpTransportPolicy.versionAtLeast("2026-07-28", "2026-07-28"))
        assertTrue(McpTransportPolicy.versionAtLeast("2025-11-25", "2025-11-25"))
        assertFalse(McpTransportPolicy.versionAtLeast("2025-11-25", "2026-07-28"))
        assertTrue(McpTransportPolicy.versionAtLeast("2026-07-28", "2025-11-25"))
    }

    @Test fun advertisedFiltersUnsupported() {
        val declared = listOf(McpTransportPolicy.STREAMABLE_HTTP, McpTransportPolicy.LEGACY_HTTP, McpTransportPolicy.STDIO)
        val versions = mapOf(
            McpTransportPolicy.STREAMABLE_HTTP to "2025-11-25",
            McpTransportPolicy.LEGACY_HTTP to "2025-11-25",
            McpTransportPolicy.STDIO to "2025-11-25"
        )
        assertEquals(listOf(McpTransportPolicy.LEGACY_HTTP, McpTransportPolicy.STDIO), McpTransportPolicy.advertised(declared, versions))
        val ok = McpTransportPolicy.advertised(declared, mapOf(
            McpTransportPolicy.STREAMABLE_HTTP to "2026-07-28",
            McpTransportPolicy.LEGACY_HTTP to "2025-11-25",
            McpTransportPolicy.STDIO to "2025-11-25"))
        assertEquals(declared, ok)
    }

    @Test fun negotiateFailsWhenRequiredUnavailable() {
        val res = McpTransportPolicy.negotiate(listOf(McpTransportPolicy.STREAMABLE_HTTP), mapOf(McpTransportPolicy.STREAMABLE_HTTP to "2025-11-25"))
        assertTrue(res.isFailure)
        val ok = McpTransportPolicy.negotiate(listOf(McpTransportPolicy.STREAMABLE_HTTP, McpTransportPolicy.STDIO),
            mapOf(McpTransportPolicy.STREAMABLE_HTTP to "2026-07-28", McpTransportPolicy.STDIO to "2025-11-25"))
        assertTrue(ok.getOrThrow().containsAll(listOf(McpTransportPolicy.STREAMABLE_HTTP, McpTransportPolicy.STDIO)))
    }

    @Test fun localEndpointNeedsLoopbackAndAuth() {
        // stdio has no origin; it only needs auth
        assertTrue(McpTransportPolicy.localEndpointProblems(null, true, McpTransportPolicy.STDIO).isEmpty())
        assertTrue(McpTransportPolicy.localEndpointProblems(null, false, McpTransportPolicy.STDIO).isNotEmpty())
        // the http family needs a loopback origin and auth
        assertTrue(McpTransportPolicy.localEndpointProblems("http://127.0.0.1:1", true, McpTransportPolicy.LEGACY_HTTP).isEmpty())
        assertTrue(McpTransportPolicy.localEndpointProblems("http://example.com", true, McpTransportPolicy.LEGACY_HTTP).isNotEmpty())
        assertTrue(McpTransportPolicy.localEndpointProblems("http://127.0.0.1:1", false, McpTransportPolicy.LEGACY_HTTP).isNotEmpty())
    }
}
