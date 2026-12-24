package ai.antigem.data.security

import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Audit trail for security-relevant events (spec Feature F.2).
 */
object SecurityAudit {

    data class AuditEvent(
        val timestamp: String,
        val event: String,
        val detail: String
    )

    private val events = ConcurrentLinkedQueue<AuditEvent>()

    fun record(event: String, detail: String) {
        events.add(AuditEvent(java.time.Instant.now().toString(), event, detail))
    }

    fun all(): List<AuditEvent> = events.toList()

    fun clear() {
        events.clear()
    }
}
