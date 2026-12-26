package ai.antigem.data.engineering.ledger

import ai.antigem.data.engineering.model.EvidenceArtifact
import ai.antigem.data.engineering.model.EvidenceLevel
import ai.antigem.data.engineering.model.RequirementRecord
import ai.antigem.data.engineering.model.RequirementStatus
import ai.antigem.data.engineering.store.EngineeringStore

/**
 * The no-loss requirement ledger (spec §51): every source requirement keeps its own immutable `SPEC-xxxx` id —
 * duplicates may link to one implementation task, but no requirement ever disappears in a merge. The Assistant reads
 * compact status summaries and ids; the full records live in the run document. A requirement closes as VERIFIED only
 * on real evidence of at least its declared evidence level — never on a worker's sentence (§51.2).
 */
class RequirementLedger(private val store: EngineeringStore) {

    /** Adds requirement records to a run (idempotent by id; existing records are never rewritten). */
    fun ingest(runId: String, records: List<RequirementRecord>) {
        store.updateRun(runId) { doc ->
            val existing = doc.requirements.associateBy { it.requirementId }
            doc.copy(requirements = doc.requirements + records.filter { it.requirementId !in existing })
        }
    }

    /** The compact Assistant view (§1.4.1): counts by status, never the full records. */
    data class Summary(val total: Int, val byStatus: Map<String, Int>, val ids: List<String>) {
        val verified: Int get() = byStatus[RequirementStatus.VERIFIED] ?: 0
        val blocked: Int get() = byStatus[RequirementStatus.BLOCKED] ?: 0
        val open: Int get() = total - verified - (byStatus[RequirementStatus.WAIVED_BY_USER] ?: 0)
    }

    fun summary(runId: String): Summary? {
        val doc = store.loadRun(runId) ?: return null
        val byStatus = doc.requirements.groupingBy { it.status }.eachCount()
        return Summary(doc.requirements.size, byStatus, doc.requirements.map { it.requirementId })
    }

    fun record(runId: String, requirementId: String): RequirementRecord? =
        store.loadRun(runId)?.requirements?.firstOrNull { it.requirementId == requirementId }

    /** Maps a requirement to its implementing phase (status → MAPPED). */
    fun map(runId: String, requirementId: String, phaseId: String) = mutate(runId, requirementId) {
        it.copy(status = if (it.status == RequirementStatus.UNMAPPED) RequirementStatus.MAPPED else it.status, phaseId = phaseId)
    }

    fun inProgress(runId: String, requirementId: String, phaseId: String) = mutate(runId, requirementId) {
        it.copy(status = RequirementStatus.IN_PROGRESS, phaseId = phaseId)
    }

    /** IMPLEMENTED with the change artifact attached (still not VERIFIED — evidence decides that). */
    fun implemented(runId: String, requirementId: String, phaseId: String, evidenceRef: String, evidenceSha256: String) =
        mutate(runId, requirementId) {
            it.copy(status = RequirementStatus.IMPLEMENTED, phaseId = phaseId,
                evidenceRefs = it.evidenceRefs + (evidenceRef to evidenceSha256))
        }

    /**
     * VERIFIED only when real evidence of at least the declared level exists (§51.2 evidence ladder): a
     * WORKER_SELF_REPORT can never verify a requirement whose acceptance demands TEST_RESULT or stronger.
     */
    fun verify(runId: String, requirementId: String, evidenceKind: String, evidenceRef: String, evidenceSha256: String): Boolean {
        val current = record(runId, requirementId) ?: return false
        val required = requiredLevelFor(current.evidenceType)
        if (evidenceRank(evidenceKind) < evidenceRank(required)) return false
        store.updateRun(runId) { doc ->
            doc.copy(requirements = doc.requirements.map {
                if (it.requirementId != requirementId) it
                else it.copy(status = RequirementStatus.VERIFIED, evidenceRefs = it.evidenceRefs + (evidenceRef to evidenceSha256),
                    reviewerAt = System.currentTimeMillis())
            })
        }
        return true
    }

    /** The user's explicit waiver — recorded with rationale, never silently applied (§51.1). */
    fun waive(runId: String, requirementId: String, rationale: String) = mutate(runId, requirementId) {
        it.copy(status = RequirementStatus.WAIVED_BY_USER, waiverRationale = rationale.take(1_000))
    }

    fun block(runId: String, requirementId: String, why: String) = mutate(runId, requirementId) {
        it.copy(status = RequirementStatus.BLOCKED)
    }

    private fun mutate(runId: String, requirementId: String, change: (RequirementRecord) -> RequirementRecord) {
        store.updateRun(runId) { doc ->
            doc.copy(requirements = doc.requirements.map { if (it.requirementId == requirementId) change(it) else it })
        } ?: return
    }

    private fun requiredLevelFor(declared: String): String =
        if (declared.isBlank()) EvidenceLevel.COMMAND_EXIT else declared

    private fun evidenceRank(kind: String): Int = when (kind) {
        EvidenceLevel.WORKER_SELF_REPORT -> 0
        EvidenceLevel.FILE_DIFF -> 1
        EvidenceLevel.COMMAND_EXIT -> 2
        EvidenceLevel.TEST_RESULT -> 3
        EvidenceLevel.BUILD_ARTIFACT -> 4
        EvidenceLevel.INDEPENDENT_REVIEW -> 5
        EvidenceLevel.DEVICE_ACCEPTANCE -> 6
        else -> 0
    }
}
