package ai.antigem.data.engineering.worker

import ai.antigem.data.agent.codex.CodexChatBackend
import ai.antigem.domain.model.AgentKind
import kotlinx.coroutines.flow.Flow

/**
 * The Codex facade (spec §48.3): thread/turn semantics stay native — a turn is only successful on a terminal
 * success state, provider-switch confirmations are preserved, and rate-limit telemetry comes from the backend's
 * real `account/rateLimits` surface (§7.3). Nothing bypasses the app-server protocol.
 */
class CodexWorkerAdapter(private val backend: CodexChatBackend = CodexChatBackend) : WorkerAdapter {
    override val agentKind = AgentKind.CODEX

    override fun capabilities(): Set<String> = setOf(
        WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.INTERRUPT,
        WorkerCapability.QUOTA_USAGE_TELEMETRY)

    override suspend fun probe(): WorkerProbe {
        backend.refreshStatus()
        val s = backend.status.value
        return WorkerProbe(
            agentKind = agentKind,
            installed = s != null,
            capabilities = capabilities(),
            notes = listOf("turn success requires the native terminal state (§48.3); prompt acceptance proves nothing",
                "provider-switch confirmation/new-thread semantics stay native"))
    }

    override suspend fun start(): WorkerResult<Unit> = op("start") { backend.start() }
    override suspend fun stop(): WorkerResult<Unit> = op("stop") { backend.stop() }

    override suspend fun interrupt(session: WorkerSessionRef, reason: String): WorkerResult<Unit> =
        op("interrupt") { backend.interrupt(session.sessionId).getOrThrow() }

    override suspend fun usageAndLimits(): WorkerResult<String> = op("usageAndLimits") {
        backend.refreshRateLimits()
        backend.rateLimits.value?.toString() ?: "UNKNOWN: account/rateLimits not refreshed yet"
    }

    override suspend fun setWorkingDirectory(path: String): WorkerResult<Unit> =
        WorkerResult.NotSupported(agentKind, "setWorkingDirectory", "Codex working directories are per-thread settings; per-thread wiring lands with the run controller")

    override suspend fun startOrAttach(request: WorkerStartRequest): WorkerResult<WorkerSessionRef> =
        WorkerResult.NotSupported(agentKind, "startOrAttach", "thread start/resume/fork wiring lands with the run controller (P06/P07)")
    override suspend fun submit(command: WorkerCommand): WorkerResult<WorkerCommandRef> =
        WorkerResult.NotSupported(agentKind, "submit", "turn start/steer/interrupt wiring lands with the run controller")
    override fun observe(session: WorkerSessionRef): Flow<WorkerEvent> = kotlinx.coroutines.flow.emptyFlow()
    override suspend fun readSnapshot(session: WorkerSessionRef): WorkerResult<WorkerSnapshot> =
        WorkerResult.NotSupported(agentKind, "readSnapshot", "app-server snapshot resync lands with the run controller")
    override suspend fun currentModel(session: WorkerSessionRef): WorkerResult<String> =
        WorkerResult.NotSupported(agentKind, "currentModel", "thread model readback lands with the strict model policy (P05)")
    override suspend fun listModels(): WorkerResult<List<String>> =
        WorkerResult.NotSupported(agentKind, "listModels", "model catalogue is callback-based; typed readback lands with P05")
    override suspend fun answerPermission(request: NativePermissionRequest, decision: PermissionDecision): WorkerResult<Unit> =
        WorkerResult.NotSupported(agentKind, "answerPermission", "native app-server approvals stay native; the run controller routes them (P08)")
    override suspend fun resume(session: WorkerSessionRef, checkpoint: WorkerCheckpointRef?): WorkerResult<WorkerSessionRef> =
        WorkerResult.NotSupported(agentKind, "resume", "native thread resume lands with the run controller")

    private inline fun <T> op(name: String, block: () -> T): WorkerResult<T> = try {
        WorkerResult.Ok(block())
    } catch (e: Exception) {
        WorkerResult.Failure("$name failed: ${e.message ?: e.javaClass.simpleName}", e)
    }
}
