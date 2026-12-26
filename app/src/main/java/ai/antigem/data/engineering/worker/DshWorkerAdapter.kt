package ai.antigem.data.engineering.worker

import ai.antigem.data.agent.dsh.DshChatBackend
import ai.antigem.domain.model.AgentKind
import kotlinx.coroutines.flow.Flow

/**
 * The DeepSeek Harness facade (spec §48.4): JSON-RPC stdio lifecycle stays in the bridge; its `streamable-http` MCP
 * config label is not taken as proof of the latest MCP revision (§48.4), and quota stays `UNKNOWN` because the
 * upstream offers no verified account-level API (§7.3) — the adapter reports that honestly instead of guessing.
 */
class DshWorkerAdapter(private val backend: DshChatBackend = DshChatBackend) : WorkerAdapter {
    override val agentKind = AgentKind.DSH

    override fun capabilities(): Set<String> = setOf(
        WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.INTERRUPT,
        WorkerCapability.MODEL_LIST, WorkerCapability.VERSION_METADATA)

    override suspend fun probe(): WorkerProbe {
        backend.refreshStatus()
        val s = backend.status.value
        return WorkerProbe(
            agentKind = agentKind,
            installed = s?.installed == true,
            version = s?.version ?: "",
            capabilities = capabilities(),
            notes = listOf("transport labels are not protocol proof: 'streamable-http' must be probed per revision (§48.4)",
                "quota is UNKNOWN: no verified account-level API (§7.3)"))
    }

    override suspend fun start(): WorkerResult<Unit> = op("start") { backend.start() }
    override suspend fun stop(): WorkerResult<Unit> = op("stop") { backend.stop() }

    override suspend fun interrupt(session: WorkerSessionRef, reason: String): WorkerResult<Unit> =
        op("interrupt") { backend.interrupt(session.sessionId).getOrThrow() }

    override suspend fun listModels(): WorkerResult<List<String>> = op("listModels") {
        backend.models.value.map { it.id }
    }

    override suspend fun usageAndLimits(): WorkerResult<String> =
        WorkerResult.NotSupported(agentKind, "usageAndLimits",
            "the upstream offers no verified account-level quota API (§7.3): quota is UNKNOWN, never inferred")

    override suspend fun setWorkingDirectory(path: String): WorkerResult<Unit> =
        WorkerResult.NotSupported(agentKind, "setWorkingDirectory", "DSH workspace is session config; wiring lands with the run controller")

    override suspend fun startOrAttach(request: WorkerStartRequest): WorkerResult<WorkerSessionRef> =
        WorkerResult.NotSupported(agentKind, "startOrAttach", "session flow lands with the run controller (P06/P07)")
    override suspend fun submit(command: WorkerCommand): WorkerResult<WorkerCommandRef> =
        WorkerResult.NotSupported(agentKind, "submit", "see startOrAttach")
    override fun observe(session: WorkerSessionRef): Flow<WorkerEvent> = kotlinx.coroutines.flow.emptyFlow()
    override suspend fun readSnapshot(session: WorkerSessionRef): WorkerResult<WorkerSnapshot> =
        WorkerResult.NotSupported(agentKind, "readSnapshot", "session reconciliation lands with the run controller")
    override suspend fun currentModel(session: WorkerSessionRef): WorkerResult<String> =
        WorkerResult.NotSupported(agentKind, "currentModel", "session model readback lands with the strict model policy (P05)")
    override suspend fun answerPermission(request: NativePermissionRequest, decision: PermissionDecision): WorkerResult<Unit> =
        WorkerResult.NotSupported(agentKind, "answerPermission", "native DSH approvals stay native; routed with P08")
    override suspend fun resume(session: WorkerSessionRef, checkpoint: WorkerCheckpointRef?): WorkerResult<WorkerSessionRef> =
        WorkerResult.NotSupported(agentKind, "resume", "native session resume lands with the run controller")

    private inline fun <T> op(name: String, block: () -> T): WorkerResult<T> = try {
        WorkerResult.Ok(block())
    } catch (e: Exception) {
        WorkerResult.Failure("$name failed: ${e.message ?: e.javaClass.simpleName}", e)
    }
}
