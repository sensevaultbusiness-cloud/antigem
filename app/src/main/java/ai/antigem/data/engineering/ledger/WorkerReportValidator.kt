package ai.antigem.data.engineering.ledger

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The structured phase-report contract (spec §9.1.3, §51.3): a machine-readable envelope the Worker Model writes at
 * the phase end. Validation is strict on purpose — a malformed or incomplete report never closes a phase (§52.1:
 * COMPLETED only when the acceptance evidence is real). "Prompt accepted" and "model says done" prove nothing.
 */
object WorkerReportValidator {

    const val SCHEMA_VERSION = 1
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    data class PhaseReport(
        val schemaVersion: Int = SCHEMA_VERSION,
        val runId: String = "",
        val phaseId: String = "",
        val worker: WorkerRef = WorkerRef(),
        val status: String = "",
        val summary: String = "",
        val requirementsImplemented: List<String> = emptyList(),
        val requirementsVerified: List<String> = emptyList(),
        val requirementsBlocked: List<String> = emptyList(),
        val changedFiles: List<ChangedFile> = emptyList(),
        val commands: List<Command> = emptyList(),
        val tests: List<Test> = emptyList(),
        val checkpointId: String? = null,
        val approvalRequests: List<String> = emptyList(),
        val nextActionProposal: String = "",
        val requiresUser: Boolean = false
    ) {
        @Serializable
        data class WorkerRef(val agent: String = "", val sessionId: String = "", val modelCanonicalId: String = "", val modelIdentityVerified: Boolean = false)
        @Serializable
        data class ChangedFile(val path: String = "", val change: String = "", val sha256: String = "")
        @Serializable
        data class Command(val commandRef: String = "", val exitCode: Int? = null)
        @Serializable
        data class Test(val name: String = "", val status: String = "", val evidenceRef: String = "")
    }

    sealed class Verdict {
        data class Valid(val report: PhaseReport) : Verdict()
        data class Invalid(val why: String) : Verdict()
    }

    val VALID_STATUSES = setOf("completed", "blocked", "failed", "needs_user")
    val VALID_TEST_STATUSES = setOf("passed", "failed", "not_run", "blocked")

    fun parse(raw: String): Verdict {
        val obj = try {
            json.parseToJsonElement(raw).jsonObject
        } catch (_: Exception) {
            return Verdict.Invalid("the phase report is not valid JSON")
        }
        val report = try {
            json.decodeFromJsonElement(PhaseReport.serializer(), obj)
        } catch (e: Exception) {
            return Verdict.Invalid("the phase report does not match schema v$SCHEMA_VERSION: ${e.message?.take(200) ?: "field error"}")
        }
        return validate(report)
    }

    fun validate(report: PhaseReport): Verdict = when {
        report.schemaVersion != SCHEMA_VERSION -> Verdict.Invalid("unsupported report schemaVersion ${report.schemaVersion}")
        report.runId.isBlank() || report.phaseId.isBlank() -> Verdict.Invalid("runId and phaseId are required")
        report.status !in VALID_STATUSES -> Verdict.Invalid("status must be one of $VALID_STATUSES")
        report.worker.agent.isBlank() || report.worker.sessionId.isBlank() -> Verdict.Invalid("worker agent and sessionId are required")
        !report.worker.modelIdentityVerified ->
            // §49.1: identity must be read back and verified — an unverified identity cannot close a phase
            Verdict.Invalid("worker model identity is not verified (§49.1 MODEL_IDENTITY_UNVERIFIED)")
        report.status == "completed" && report.checkpointId.isNullOrBlank() ->
            Verdict.Invalid("a completed phase must reference its checkpoint")
        report.status == "completed" && report.tests.any { it.status !in VALID_TEST_STATUSES } ->
            Verdict.Invalid("test status must be one of $VALID_TEST_STATUSES")
        else -> Verdict.Valid(report)
    }

    /**
     * The phase gate (§9.5.2, §52.2): 'completed' stands only when no test failed and nothing is blocked —
     * otherwise the phase stays open even though the report itself is well-formed.
     */
    fun gateClosesPhase(report: PhaseReport): Boolean =
        report.status == "completed" && report.tests.none { it.status == "failed" } && report.requirementsBlocked.isEmpty() &&
            report.tests.isNotEmpty() // "no tests" is not completion evidence either (§17.5 quality gates)
}
