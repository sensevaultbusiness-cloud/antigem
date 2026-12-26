package ai.antigem.data.engineering.worker

import ai.antigem.data.agent.opencode.OpenCodeChatBackend
import ai.antigem.domain.model.AgentKind
import kotlinx.coroutines.flow.Flow

/**
 * The OpenCode facade: delegates to the real [OpenCodeChatBackend] surface and honestly returns [WorkerResult.NotSupported]
 * for operations this adapter revision does not drive yet (spec §8.1: unsupported must be explicit, never a silent
 * no-op). The bridge keeps owning the `opencode serve` process (§48.1); nothing here edits the worker's config.
 */
class OpenCodeWorkerAdapter(private val backend: OpenCodeChatBackend = OpenCodeChatBackend) : WorkerAdapter {
    override val agentKind = AgentKind.OPENCODE

    override fun capabilities(): Set<String> = setOf(
        WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.SET_WORKING_DIRECTORY,
        WorkerCapability.INTERRUPT, WorkerCapability.VERSION_METADATA)

    override suspend fun probe(): WorkerProbe {
        backend.refreshStatus()
        val s = backend.status.value
        return WorkerProbe(
            agentKind = agentKind,
            installed = s?.installed == true,
            version = s?.version ?: "",
            capabilities = capabilities(),
            notes = listOf("the native event stream is volatile; completion requires session-state resync (§48.1)",
                "provider credentials are metadata-only; the Assistant never reads them"))
    }

    override suspend fun start(): WorkerResult<Unit> = op("start") { backend.start() }
    override suspend fun stop(): WorkerResult<Unit> = op("stop") { backend.stop() }

    override suspend fun setWorkingDirectory(path: String): WorkerResult<Unit> =
        op("setWorkingDirectory") { backend.setWorkspaceOfNewChat(path) }

    override suspend fun listModels(): WorkerResult<List<String>> =
        WorkerResult.NotSupported(agentKind, "listModels",
            "the OpenCode model catalogue is refreshed live by its own model picker (refreshModels); typed readback lands with P05")

    override suspend fun interrupt(session: WorkerSessionRef, reason: String): WorkerResult<Unit> =
        runCatchingOp("interrupt") { backend.interrupt(session.sessionId).getOrThrow() }

    override suspend fun startOrAttach(request: WorkerStartRequest): WorkerResult<WorkerSessionRef> =
        WorkerResult.NotSupported(agentKind, "startOrAttach",
            "session flow is wired through the run-controller integration (P06/P07); this adapter revision drives process control only")
    override suspend fun submit(command: WorkerCommand): WorkerResult<WorkerCommandRef> =
        WorkerResult.NotSupported(agentKind, "submit", "see startOrAttach: the bootstrap envelope lands with the run controller")
    override fun observe(session: WorkerSessionRef): Flow<WorkerEvent> =
        kotlinx.coroutines.flow.emptyFlow() // wired with the run controller; an empty flow is never treated as completion
    override suspend fun readSnapshot(session: WorkerSessionRef): WorkerResult<WorkerSnapshot> =
        WorkerResult.NotSupported(agentKind, "readSnapshot", "native session snapshot resync lands with the run controller (§48.1)")
    override suspend fun currentModel(session: WorkerSessionRef): WorkerResult<String> =
        WorkerResult.NotSupported(agentKind, "currentModel", "session model readback lands with the strict model policy (P05)")
    override suspend fun answerPermission(request: NativePermissionRequest, decision: PermissionDecision): WorkerResult<Unit> =
        WorkerResult.NotSupported(agentKind, "answerPermission",
            "OpenCode approvals answer through its own session permission surface; the run controller routes them (P08)")
    override suspend fun resume(session: WorkerSessionRef, checkpoint: WorkerCheckpointRef?): WorkerResult<WorkerSessionRef> =
        WorkerResult.NotSupported(agentKind, "resume", "native session resume lands with the run controller")
    override suspend fun usageAndLimits(): WorkerResult<String> =
        WorkerResult.NotSupported(agentKind, "usageAndLimits",
            "OpenCode exposes per-turn usage only; no account-level quota API exists (§7.3) — quota stays UNKNOWN")

    private inline fun <T> op(name: String, block: () -> T): WorkerResult<T> = try {
        WorkerResult.Ok(block())
    } catch (e: Exception) {
        WorkerResult.Failure("$name failed: ${e.message ?: e.javaClass.simpleName}", e)
    }
}
