package ai.antigem.data.engineering.environment

/**
 * The Environment Center coordinator (spec P10): install only the selected packs, sequentially,
 * with preflight problems (unknown id, duplicate, remote-only in selection) blocking the install.
 */
object EnvironmentPackCoordinator {

    data class PreflightProblem(val packId: String, val why: String)

    data class Preflight(val selected: List<String>, val ok: Boolean, val problems: List<PreflightProblem>)

    fun preflight(selected: List<String>): Preflight {
        val problems = ArrayList<PreflightProblem>()
        val seen = HashSet<String>()
        for (id in selected) {
            if (id !in seen) {
                seen.add(id)
                if (CapabilityPackRegistry.find(id) == null)
                    problems += PreflightProblem(id, "unknown pack $id")
            } else {
                problems += PreflightProblem(id, "duplicate pack $id in selection")
            }
            val pack = CapabilityPackRegistry.find(id)
            if (pack != null && pack.host != "local")
                problems += PreflightProblem(id, "remote-only pack $id cannot be auto-installed (labeled REMOTE_ONLY)")
            if (pack != null && "offline" in pack.network)
                problems += PreflightProblem(id, "pack $id requires network but declares offline")
        }
        return Preflight(selected, problems.isEmpty(), problems)
    }

    /** Install only the selected packs (selection is explicit; unselected packs stay NOT_INSTALLED). */
    fun install(selected: List<String>): Result<List<String>> {
        val pre = preflight(selected)
        if (!pre.ok) return Result.failure(IllegalStateException("preflight failed: " + pre.problems.joinToString("; ")))
        return runCatching {
            selected.forEach { id -> CapabilityPackRegistry.install(id).getOrThrow() }
            selected.toList()
        }
    }

    /** Uninstall the selected packs (safe: only installed ones are removed). */
    fun uninstall(selected: List<String>): Boolean {
        var removed = false
        selected.forEach { id -> if (CapabilityPackRegistry.uninstall(id)) removed = true }
        return removed
    }
}
