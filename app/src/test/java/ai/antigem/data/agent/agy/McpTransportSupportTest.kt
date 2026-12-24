package ai.antigem.data.agent.agy

import ai.antigem.data.modelhub.McpAuth
import ai.antigem.data.modelhub.McpTransport
import ai.antigem.data.modelhub.UnifiedMcpEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class McpTransportSupportTest {

    private fun entryWith(transports: List<McpTransport>) = UnifiedMcpEntry(
        id = "test",
        name = "Test MCP",
        adapterId = null,
        publisher = "Test",
        officialSourceUrl = "https://example.test/mcp",
        purpose = "test purpose",
        transports = transports,
        runtime = "remote",
        version = null,
        supportedAgents = listOf("Claude Code"),
        requiredAuth = McpAuth.NONE,
        requiredScopes = listOf("test"),
        localOrRemote = false,
        networkRequirement = "network",
        permissions = listOf("test:read"),
        sizeEstimate = null,
        license = null,
        notes = null
    )

    @Test
    fun stdioStreamableAndLegacySseAreMapped() {
        val configs = buildMcpTransportConfig(entryWith(listOf(McpTransport.STDIO, McpTransport.STREAMABLE_HTTP, McpTransport.LEGACY_SSE)))
        assertEquals(3, configs.size)
        assertEquals("stdio", configs[0].kind)
        assertEquals("streamable-http", configs[1].kind)
        assertEquals("legacy-sse", configs[2].kind)
    }

    @Test
    fun stdioOnlyYieldsSingleStdioConfig() {
        val configs = buildMcpTransportConfig(entryWith(listOf(McpTransport.STDIO)))
        assertEquals(1, configs.size)
        assertEquals("stdio", configs[0].kind)
    }

    @Test
    fun streamableHttpYieldsUrlConfig() {
        val configs = buildMcpTransportConfig(entryWith(listOf(McpTransport.STREAMABLE_HTTP)))
        assertEquals(1, configs.size)
        assertEquals("streamable-http", configs[0].kind)
        assertEquals("https://example.test/mcp", configs[0].url)
    }
}
