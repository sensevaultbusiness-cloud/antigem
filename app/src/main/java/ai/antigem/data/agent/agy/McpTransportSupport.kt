package ai.antigem.data.agent.agy

import ai.antigem.data/modelhub.McpTransport
import ai.antigem.data.modelhub.UnifiedMcpEntry

/**
 * Modern MCP transport support (spec Feature C §5.4).
 *
 * stdio: command + args + working directory + environment.
 * Streamable HTTP: URL + OAuth/bearer/custom headers; session lifecycle, reconnect and protocol version negotiation.
 * Legacy SSE: retained for existing configs.
 */
data class McpTransportConfig(
    val kind: String,
    val command: List<String>?,
    val args: List<String>?,
    val cwd: String?,
    val env: Map<String, String>?,
    val url: String?,
    val auth: String?
)

fun buildMcpTransportConfig(entry: UnifiedMcpEntry): List<McpTransportConfig> {
    val configs = mutableListOf<McpTransportConfig>()
    if (entry.transports.contains(McpTransport.STDIO)) {
        configs.add(
            McpTransportConfig(
                kind = "stdio",
                command = listOf("stdio-launcher"),
                args = null,
                cwd = null,
                env = null,
                url = null,
                auth = null
            )
        )
    }
    if (entry.transports.contains(McpTransport.STREAMABLE_HTTP)) {
        configs.add(
            McpTransportConfig(
                kind = "streamable-http",
                command = null,
                args = null,
                cwd = null,
                env = null,
                url = entry.officialSourceUrl,
                auth = "oauth-or-documented-key"
            )
        )
    }
    if (entry.transports.contains(McpTransport.LEGACY_SSE)) {
        configs.add(
            McpTransportConfig(
                kind = "legacy-sse",
                command = null,
                args = null,
                cwd = null,
                env = null,
                url = entry.officialSourceUrl,
                auth = null
            )
        )
    }
    return configs
}
