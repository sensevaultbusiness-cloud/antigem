package ai.antigem.data.engineering.worker

import ai.antigem.data.agent.agy.AgyChatBackend
import ai.antigem.domain.model.AgentKind
import kotlinx.coroutines.flow.Flow

/**
 * The AGY/Antigravity facade (spec §48.5): reuses the hub bridge, instance lifecycle and the real quota summary.
 * Telemetry may be absent or user-disabled: that state stays `UNKNOWN`, never `0` or `AVAILABLE` (§7.3/§48.5).
 */
class AgyWorkerAdapter(private val backend: AgyChatBackend = AgyChatBackend) : WorkerAdapter {
    override val agentKind = AgentKind.AGY

    override fun capabilities(): Set<String> = setOf(
        WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.INTERRUPT,
        WorkerCapability.QUOTA_USAGE_TELEMETRY)

    override suspend fun probe(): WorkerProbe {
        backend.checkBridgeHealth()
        return WorkerProbe(
            agentKind = agentKind, installed = true, capabilities = capabilities(),
            notes = listOf("quota telemetry may be disabled or absent; unavailable stays UNKNOWN (§48.5)",
                "instance lifecycle stays with the hub bridge"))
    }

    override suspend fun start(): WorkerResult<Unit> = op("start") { backend.start() }
    override suspend fun interrupt(session: WorkerSessionRef, reason: String): WorkerResult<Unit> =
        op("interrupt") { backend.stopStreaming() }

    override suspend fun usageAndLimits(): WorkerResult<String> = op("usageAndLimits") {
        backend.quotaSummary.value?.toString() ?: "UNKNOWN: quota summary not refreshed (it may be disabled or absent)"
    }

    override suspend fun stop(): WorkerResult<Unit> =
        WorkerResult.NotSupported(agentKind, "stop", "the AGY bridge lifecycle is owned by the app service layer")

    override suspend fun setWorkingDirectory(path: String): WorkerResult<Unit> =
        WorkerResult.NotSupported(agentKind, "setWorkingDirectory", "AGY instances carry their own project binding")

    override suspend fun startOrAttach(request: WorkerStartRequest): WorkerResult<WorkerSessionRef> =
        WorkerResult.NotSupported(agentKind, "startOrAttach", "instance creation lands with the run controller (P06/P07)")
    override suspend fun submit(command: WorkerCommand): WorkerResult<WorkerCommandRef> =
        WorkerResult.NotSupported(agentKind, "submit", "see startOrAttach")
    override fun observe(session: WorkerSessionRef): Flow<WorkerEvent> = kotlinx.coroutines.flow.emptyFlow()
    override suspend fun readSnapshot(session: WorkerSessionRef): WorkerResult<WorkerSnapshot> =
        WorkerResult.NotSupported(agentKind, "readSnapshot", "instance state resync lands with the run controller")
    override suspend fun currentModel(session: WorkerSessionRef): WorkerResult<String> =
        WorkerResult.NotSupported(agentKind, "currentModel", "identity readback lands with the strict model policy (P05)")
    override suspend fun listModels(): WorkerResult<List<String>> =
        WorkerResult.NotSupported(agentKind, "listModels", "available models surface through the AGY model picker; typed readback lands with P05")
    override suspend fun answerPermission(request: NativePermissionRequest, decision: PermissionDecision): WorkerResult<Unit> =
        WorkerResult.NotSupported(agentKind, "answerPermission", "AGY approvals route through the hub; wired with P08")
    override suspend fun resume(session: WorkerSessionRef, checkpoint: WorkerCheckpointRef?): WorkerResult<WorkerSessionRef> =
        WorkerResult.NotSupported(agentKind, "resume", "instance reattachment lands with the run controller")

    private inline fun <T> op(name: String, block: () -> T): WorkerResult<T> = try {
        WorkerResult.Ok(block())
    } catch (e: Exception) {
        WorkerResult.Failure("$name failed: ${e.message ?: e.javaClass.simpleName}", e)
    }
}
