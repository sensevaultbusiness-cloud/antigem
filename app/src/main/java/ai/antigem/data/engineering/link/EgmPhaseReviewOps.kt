package ai.antigem.data.engineering.link

import ai.antigem.data.engineering.model.EgmPhaseReview
import ai.antigem.data.engineering.model.EngineeringRunDocument
import ai.antigem.data.engineering.model.EngineeringPhase

/**
 * EGM review records for the run document (spec P09: "EGM review report attaches to phase").
 * A review is stored next to the phase it belongs to; it also sets the phase's validated report
 * artifact ref, so the phase carries the EGM report.
 */
object EgmPhaseReviewOps {

    /** Record an EGM review for a phase. Unknown phase ⇒ failure. */
    fun record(runDoc: EngineeringRunDocument, review: EgmPhaseReview): Result<EngineeringRunDocument> {
        val phase = runDoc.phases.firstOrNull { it.phaseId == review.phaseId }
            ?: return Result.failure(IllegalStateException("EGM review names phase ${review.phaseId}, which is not in the run's plan"))
        val phaseWithRef = phase.copy(reportArtifactRef = review.reportRef ?: "egm-review:${review.phaseId}")
        val next = runDoc.copy(
            phases = runDoc.phases.map { if (it.phaseId == review.phaseId) phaseWithRef else it },
            egmReviews = runDoc.egmReviews.filterNot { it.phaseId == review.phaseId } + review
        )
        return Result.success(next)
    }

    /** The review attached to a phase, if any. */
    fun reviewOf(runDoc: EngineeringRunDocument?, phaseId: String): EgmPhaseReview? =
        runDoc?.egmReviews?.firstOrNull { it.phaseId == phaseId }

    /**
     * Whether a review attached to the phase blocks its completion: a review with passed=false
     * ("review failure does not pass").
     */
    fun blocksPhase(runDoc: EngineeringRunDocument?, phaseId: String): Boolean {
        val r = reviewOf(runDoc, phaseId) ?: return false
        return !r.passed
    }
}
