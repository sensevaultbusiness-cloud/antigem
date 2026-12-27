package ai.antigem.data.engineering.runner

import ai.antigem.data.engineering.ledger.WorkerBootstrapBuilder
import ai.antigem.data.engineering.model.EngineeringPhase
import ai.antigem.data.engineering.model.EngineeringProjectProfile
import ai.antigem.data.engineering.model.PhaseStatus

/**
 * Phase coordination (spec §9.3, §9.4): deterministic dependency-ordered dispatch of work units, the compact
 * bootstrap envelope per dispatch (paths and hashes only, via the P06 builder), and explicit "what runs next" answers
 * the controller trusts. No parallel task may run against a dependency that has not genuinely completed.
 */
object PhaseCoordinator {

    /** The next phases whose dependencies are all COMPLETED/NOT_APPLICABLE, in declared order (a stable topological walk). */
    fun readyPhases(phases: List<EngineeringPhase>): List<EngineeringPhase> {
        val byId = phases.associateBy { it.phaseId }
        return phases.filter { it.status == PhaseStatus.PENDING }
            .filter { p -> p.dependencies.all { byId[it]?.status == PhaseStatus.COMPLETED || byId[it]?.status == PhaseStatus.NOT_APPLICABLE } }
            .sortedBy { it.order }
    }

    /** A dependency cycle or unknown id is refused loudly, never looped through (§15 workspace safety). */
    fun validateGraph(phases: List<EngineeringPhase>): List<String> {
        val problems = ArrayList<String>()
        val ids = phases.map { it.phaseId }.toSet()
        phases.forEach { p ->
            p.dependencies.forEach { d -> if (d !in ids) problems += "${p.phaseId} depends on unknown phase $d" }
        }
        // cycle check: repeatedly remove phases whose dependencies are all (transitively) satisfied
        var remaining = phases.toMutableList()
        var guard = 0
        while (remaining.isNotEmpty() && guard++ < phases.size + 1) {
            val resolvable = remaining.filter { p -> p.dependencies.all { d -> remaining.none { it.phaseId == d } } }
            if (resolvable.isEmpty()) { problems += "dependency cycle among: ${remaining.map { it.phaseId }}"; break }
            remaining.removeAll(resolvable.toSet())
        }
        return problems
    }

    data class Dispatch(val phaseId: String, val workUnitId: String, val bootstrap: String)

    /**
     * Builds the one dispatch artifact for a phase: a work-unit id and the compact bootstrap envelope (§9.1.1). The
     * controller persists this dispatch once and re-sends only when its run ledger shows the worker never received
     * it — never on blind recovery (§52.2 step 12).
     */
    fun dispatchFor(profile: EngineeringProjectProfile, phase: EngineeringPhase, runId: String, reportPath: String,
                    requiredModelLabel: String): Result<Dispatch> =
        WorkerBootstrapBuilder.build(profile, phase.phaseId, workUnitId = "${runId}-${phase.phaseId}", reportPath = reportPath,
            requiredModelLabel = requiredModelLabel).mapCatching { bootstrap ->
            Dispatch(phase.phaseId, "${runId}-${phase.phaseId}", bootstrap)
        }
}
