package ai.antigem.data.modelhub

/**
 * Startup reconciliation for persisted modelhub records (spec §13).
 *
 * Rules:
 * - A recorded installation whose storage file is missing is marked NEEDS_REPAIR
 *   (it must not show as installed).
 * - A download task that is resumable/paused and whose file is missing is reported
 *   as resumable.
 */
data class ReconcileAction(val kind: String, val detail: String)

fun reconcile(store: ModelHubStore, fileProbe: (String) -> Boolean): List<ReconcileAction> {
    val actions = mutableListOf<ReconcileAction>()
    for (inst in store.installations()) {
        val path = inst.storagePath ?: continue
        if (!fileProbe(path)) {
            store.saveInstallation(inst.copy(state = "NEEDS_REPAIR"))
            actions.add(ReconcileAction("installation", "installation ${inst.id} file missing -> NEEDS_REPAIR"))
        }
    }
    for (task in store.downloadTasks()) {
        if (task.status == "RESUMABLE" || task.status == "PAUSED") {
            val path = task.destinationPath
            if (path == null || !fileProbe(path)) {
                actions.add(ReconcileAction("download", "download task ${task.id} file missing -> resumable"))
            }
        }
    }
    return actions
}
