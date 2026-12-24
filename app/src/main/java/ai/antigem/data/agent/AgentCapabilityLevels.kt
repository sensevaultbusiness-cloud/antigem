package ai.antigem.data.agent

/**
 * Capability levels (spec Feature G §7.3).
 *
 * A protocol-compatible server does not guarantee model-level tool-use capability; tests must verify both.
 */
enum class AgentCapabilityLevel {
    CHAT_ONLY,
    MULTI_TURN_CHAT,
    STREAMING_CHAT,
    TOOL_CALL_BASIC,
    TOOL_CALL_MULTI_STEP,
    CLAUDE_MESSAGES_COMPATIBLE,
    CLAUDE_CODE_AGENT_VERIFIED,
    OPENCODE_AGENT_VERIFIED
}

val AGENT_CAPABILITY_LEVELS: List<AgentCapabilityLevel> = listOf(
    AgentCapabilityLevel.CHAT_ONLY,
    AgentCapabilityLevel.MULTI_TURN_CHAT,
    AgentCapabilityLevel.STREAMING_CHAT,
    AgentCapabilityLevel.TOOL_CALL_BASIC,
    AgentCapabilityLevel.TOOL_CALL_MULTI_STEP,
    AgentCapabilityLevel.CLAUDE_MESSAGES_COMPATIBLE,
    AgentCapabilityLevel.CLAUDE_CODE_AGENT_VERIFIED,
    AgentCapabilityLevel.OPENCODE_AGENT_VERIFIED
)
