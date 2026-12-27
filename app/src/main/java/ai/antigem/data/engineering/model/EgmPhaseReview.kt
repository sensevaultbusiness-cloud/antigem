package ai.antigem.data.engineering.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * An EGM review report attached to an Engineering phase (spec P09: "EGM review report attaches to phase").
 * The review is a typed record — untrusted EGM prose can never enter it; only the reviewer, the pass/fail
 * verdict and the report artifact ref are recorded.
 */
@Serializable
data class EgmPhaseReview(
    @SerialName("phase_id") val phaseId: String,
    val reviewer: String,
    val passed: Boolean,
    val issues: List<String> = emptyList(),
    /** Path/URI of the EGM review report artifact for this phase; defaults to a synthetic ref. */
    val reportRef: String? = null
)
