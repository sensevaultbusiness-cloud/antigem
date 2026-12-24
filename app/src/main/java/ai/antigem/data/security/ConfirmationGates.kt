package ai.antigem.data.security

/**
 * Confirmation gates for write/destructive MCP actions and shell commands outside the workspace
 * (spec Feature F.2).
 */
object ConfirmationGates {

    fun confirm(action: String): Boolean {
        // Default policy: destructive actions require explicit user confirmation.
        return false
    }

    fun confirmOrDeny(action: String): Boolean {
        return confirm(action)
    }
}
