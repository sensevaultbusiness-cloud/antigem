package ai.antigem.data.engineering.ledger

import ai.antigem.data.engineering.model.EvidenceArtifact
import ai.antigem.data.engineering.store.EngineeringStore

/**
 * The EvidenceVault's run-scoped recording side (spec §47.1): artifacts are hashed and linked to their source
 * run/phase/requirement; the ledger stores references, never contents. Full logs and artifacts stay on disk in the
 * workspace (§1.6 context discipline).
 */
class EvidenceRegistry(private val store: EngineeringStore) {

    fun register(runId: String, artifact: EvidenceArtifact) {
        store.updateRun(runId) { doc ->
            val without = doc.evidence.filterNot { it.artifactId == artifact.artifactId }
            doc.copy(evidence = without + artifact)
        }
    }

    fun evidenceFor(runId: String, requirementId: String): List<EvidenceArtifact> =
        store.loadRun(runId)?.evidence?.filter { it.sourceRequirementId == requirementId } ?: emptyList()

    fun artifact(runId: String, artifactId: String): EvidenceArtifact? =
        store.loadRun(runId)?.evidence?.firstOrNull { it.artifactId == artifactId }
}
