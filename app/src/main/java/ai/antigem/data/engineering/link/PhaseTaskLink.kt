package ai.antigem.data.engineering.link

import ai.antigem.data.engineering.model.EngineeringPhase
import ai.antigem.data.teams.TaskStatus
import ai.antigem.data.teams.TeamTask

/**
 * Phase↔Team task linking (spec P09: "each Engineering phase can link to Team task").
 * Teams stays the task system; the phase is only a thin overlay, so the link is a stored reference
 * (idempotent) plus pure resolution rules — no parallel scheduler is introduced.
 */
object PhaseTaskLink {

    /** Idempotently link a phase to a Teams task id (the exact scope is the task id). */
    fun link(phase: EngineeringPhase, taskId: String): EngineeringPhase {
        if (taskId in phase.teamTaskIds) return phase
        return phase.copy(teamTaskIds = phase.teamTaskIds + taskId)
    }

    /** Resolve a phase's linked task ids to the actual tasks (unknown ids are ignored). */
    fun linkedTasks(tasks: List<TeamTask>, phase: EngineeringPhase): List<TeamTask> =
        phase.teamTaskIds.mapNotNull { id -> tasks.firstOrNull { it.id == id } }

    /** A linked task genuinely satisfies the phase only when the task is done. */
    fun taskSatisfiesPhase(task: TeamTask): Boolean = task.status == TaskStatus.DONE

    /**
     * A phase with linked tasks may only be considered task-satisfied when every linked task is done;
     * a failed/cancelled/running/waiting task keeps the phase unsatisfied.
     */
    fun tasksSatisfyPhase(phase: EngineeringPhase, tasks: List<TeamTask>): Boolean {
        val linked = linkedTasks(tasks, phase)
        return linked.isNotEmpty() && linked.all { taskSatisfiesPhase(it) }
    }
}
