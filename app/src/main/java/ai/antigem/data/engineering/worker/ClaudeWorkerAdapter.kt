package ai.antigem.data.engineering.worker

import ai.antigem.data.agent.claude.ClaudeChatBackend
import ai.antigem.domain.model.AgentKind
import kotlinx.coroutines.flow.Flow

/**
 * The Claude Code facade (spec §48.2): native approvals route to the real backend (`rejectTool` is wired; allow-flows
 * stay on Claude's own approval surface until the run controller wires them), interrupts stop the live stream, and
 * rate-limit telemetry is read from the backend's live `rate_limit_event` state — never invented.
 */
class ClaudeWorkerAdapter(private val backend: ClaudeChatBackend = ClaudeChatBackend) : WorkerAdapter {
    override val agentKind = AgentKind.CLAUDE

    override fun capabilities(): Set<String> = setOf(
        WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.SET_WORKING_DIRECTORY,
        WorkerCapability.INTERRUPT, WorkerCapability.NATIVE_APPROVAL_EVENTS, WorkerCapability.QUOTA_USAGE_TELEMETRY)

    override suspend fun probe(): WorkerProbe = WorkerProbe(
        agentKind = agentKind, installed = true, capabilities = capabilities(),
        notes = listOf("provider process changes are deferred until the current reply ends (§8.3)",
            "allow-decisions route through Claude's native permission surface; deny is wired here"))

    override suspend fun start(): WorkerResult<Unit> = op("start") { backend.start() }
    override suspend fun stop(): WorkerResult<Unit> = op("stop") { backend.stop() }

    override suspend fun setWorkingDirectory(path: String): WorkerResult<Unit> =
        op("setWorkingDirectory") { backend.setWorkspaceOfNewChat(path) }

    override suspend fun interrupt(session: WorkerSessionRef, reason: String): WorkerResult<Unit> =
        op("interrupt") { backend.stopStreaming() }

    override suspend fun answerPermission(request: NativePermissionRequest, decision: PermissionDecision): WorkerResult<Unit> =
        when (decision) {
            PermissionDecision.DENY -> op("answerPermission.deny") { backend.rejectToolById(request.requestId, "denied by the user (Engineering Assistant)") }
            else -> WorkerResult.NotSupported(agentKind, "answerPermission.allow",
                "allow-decisions run through Claude's own approval surface (approveTool needs the live ToolCall); the run controller routes them (P08)")
        }

    override suspend fun usageAndLimits(): WorkerResult<String> = op("usageAndLimits") {
        val limits = backend.rateLimits.value
        if (limits.isEmpty()) "UNKNOWN: no live rate_limit_event observed yet" else limits.toString()
    }

    override suspend fun startOrAttach(request: WorkerStartRequest): WorkerResult<WorkerSessionRef> =
        WorkerResult.NotSupported(agentKind, "startOrAttach", "wired with the run controller (P06/P07)")
    override suspend fun submit(command: WorkerCommand): WorkerResult<WorkerCommandRef> =
        WorkerResult.NotSupported(agentKind, "submit", "see startOrAttach")
    override fun observe(session: WorkerSessionRef): Flow<WorkerEvent> = kotlinx.coroutines.flow.emptyFlow()
    override suspend fun readSnapshot(session: WorkerSessionRef): WorkerResult<WorkerSnapshot> =
        WorkerResult.NotSupported(agentKind, "readSnapshot", "stream-json snapshot resync lands with the run controller")
    override suspend fun currentModel(session: WorkerSessionRef): WorkerResult<String> =
        WorkerResult.NotSupported(agentKind, "currentModel", "identity readback lands with the strict model policy (P05)")
    override suspend fun listModels(): WorkerResult<List<String>> =
        WorkerResult.NotSupported(agentKind, "listModels", "model catalogue readback is callback-based (fetchProviderModels); wired with P05")
    override suspend fun resume(session: WorkerSessionRef, checkpoint: WorkerCheckpointRef?): WorkerResult<WorkerSessionRef> =
        WorkerResult.NotSupported(agentKind, "resume", "session continuation (`claude --resume`) lands with the run controller")

    private inline fun <T> op(name: String, block: () -> T): WorkerResult<T> = try {
        WorkerResult.Ok(block())
    } catch (e: Exception) {
        WorkerResult.Failure("$name failed: ${e.message ?: e.javaClass.simpleName}", e)
    }
}
