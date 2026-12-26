package ai.antigem.data.engineering.worker

import ai.antigem.domain.model.AgentKind
import kotlinx.coroutines.flow.Flow

/**
 * The typed Worker Agent control contract (spec §47.3, §8): one facade over the five existing agent backends — the
 * bridge keeps owning the worker processes, the backends keep owning their provider config and credentials, and the
 * Assistant controls sessions only through these narrow, honest operations. Every operation a backend does not truly
 * support returns [WorkerResult.NotSupported] with a reason; no UI control may claim an untested capability (§23.8.3).
 */

/** The capabilities negotiated independently per installed worker (spec §47.3 minimum list). */
object WorkerCapability {
    const val LAUNCH = "LAUNCH"
    const val ATTACH_RESUME = "ATTACH_RESUME"
    const val PERSISTENT_SESSION_ID = "PERSISTENT_SESSION_ID"
    const val SET_WORKING_DIRECTORY = "SET_WORKING_DIRECTORY"
    const val SEND_PROMPT = "SEND_PROMPT"
    const val STEER_PROMPT = "STEER_PROMPT"
    const val INTERRUPT = "INTERRUPT"
    const val PROCESS_STATUS = "PROCESS_STATUS"
    const val STREAMED_TEXT_EVENTS = "STREAMED_TEXT_EVENTS"
    const val TOOL_CALL_EVENTS = "TOOL_CALL_EVENTS"
    const val NATIVE_APPROVAL_EVENTS = "NATIVE_APPROVAL_EVENTS"
    const val MODEL_IDENTITY_READBACK = "MODEL_IDENTITY_READBACK"
    const val MODEL_LIST = "MODEL_LIST"
    const val QUOTA_USAGE_TELEMETRY = "QUOTA_USAGE_TELEMETRY"
    const val WORKSPACE_READBACK = "WORKSPACE_READBACK"
    const val CHECKPOINT_FORK = "CHECKPOINT_FORK"
    const val VERSION_METADATA = "VERSION_METADATA"
    const val RECONNECT_RESYNC = "RECONNECT_RESYNC"
    val ALL = listOf(LAUNCH, ATTACH_RESUME, PERSISTENT_SESSION_ID, SET_WORKING_DIRECTORY, SEND_PROMPT, STEER_PROMPT,
        INTERRUPT, PROCESS_STATUS, STREAMED_TEXT_EVENTS, TOOL_CALL_EVENTS, NATIVE_APPROVAL_EVENTS,
        MODEL_IDENTITY_READBACK, MODEL_LIST, QUOTA_USAGE_TELEMETRY, WORKSPACE_READBACK, CHECKPOINT_FORK,
        VERSION_METADATA, RECONNECT_RESYNC)
}

/** What a probe learned about one installed worker: versions, capabilities and honest gaps (§8.1.2). */
data class WorkerProbe(
    val agentKind: AgentKind,
    val installed: Boolean,
    val version: String = "",
    /** The audited base set refined by the runtime probe — never a hardcoded "everything works". */
    val capabilities: Set<String> = emptySet(),
    /** Machine-usable state the run ledger records (§48.1: e.g. "event stream is volatile"). */
    val notes: List<String> = emptyList()
)

/** A worker session handle: the native agent's own session id plus the workspace it runs in. */
data class WorkerSessionRef(val agentKind: AgentKind, val sessionId: String, val workspacePath: String)

data class WorkerStartRequest(
    val projectId: String,
    val workspacePath: String,
    /** Instruction file path the worker reads itself (spec §9.1.1 bootstrap envelope). */
    val instructionPath: String,
    /** The exact model route the Model Policy resolved (never a display name). */
    val providerModelId: String,
    val resumeSessionId: String? = null
)

data class WorkerCommand(val sessionId: String, val prompt: String, val phaseId: String, val workUnitId: String)
data class WorkerCommandRef(val commandId: String, val sessionId: String)

/** A snapshot of authoritative native state used to reconcile after disconnects (§48.1: resync, never replay blind). */
data class WorkerSnapshot(
    val sessionId: String,
    val running: Boolean,
    /** Native terminal status when known: "done" | "failed" | "timeout" | "stopped" | "" (still running/unknown). */
    val terminalStatus: String,
    val activeModelId: String = "",
    val lastEventCursor: String? = null
)

data class NativePermissionRequest(val requestId: String, val sessionId: String, val summary: String, val riskTier: String)
enum class PermissionDecision { ALLOW_ONCE, ALLOW_PROJECT_RULE, DENY }
data class WorkerCheckpointRef(val checkpointId: String)

/**
 * Typed events from the worker's native surface. [WorkerEvent.PromptAccepted] and [WorkerEvent.StreamClosed] are
 * deliberately NOT completion — see [AdapterContractRules] (spec §8.1.2, §48.1).
 */
sealed class WorkerEvent {
    /** The session this event belongs to, or null when it is not session-scoped. */
    abstract val sessionId: String?

    data class PromptAccepted(val commandRef: WorkerCommandRef) : WorkerEvent() {
        override val sessionId: String? get() = commandRef.sessionId
    }
    data class TextDelta(override val sessionId: String, val text: String) : WorkerEvent()
    data class ToolCall(override val sessionId: String, val toolName: String, val approved: Boolean?) : WorkerEvent()
    data class PermissionRequested(val request: NativePermissionRequest) : WorkerEvent() {
        override val sessionId: String? get() = request.sessionId
    }
    data class QuestionAsked(override val sessionId: String, val question: String) : WorkerEvent()
    data class Completed(override val sessionId: String, val terminalStatus: String, val answer: String) : WorkerEvent()
    data class Failed(override val sessionId: String, val reason: String) : WorkerEvent()
    data class Interrupted(override val sessionId: String, val reason: String) : WorkerEvent()
    data class UsageReport(override val sessionId: String, val inputTokens: Long?, val outputTokens: Long?, val cost: Double?) : WorkerEvent()
    data class StreamClosed(override val sessionId: String, val unexpected: Boolean) : WorkerEvent()
}

/** The honest result channel: unsupported operations are explicit, never silent no-ops (§8.1). */
sealed class WorkerResult<out T> {
    data class Ok<T>(val value: T) : WorkerResult<T>()
    data class NotSupported(val agentKind: AgentKind, val operation: String, val why: String) : WorkerResult<Nothing>()
    data class Failure(val why: String, val cause: Throwable? = null) : WorkerResult<Nothing>()
}

/**
 * The facade every per-agent adapter implements. Adapters compose the existing Kotlin backends/bridge clients and
 * never own a second process manager (§44.1); permission answering can only *route* the agent's own approval flow —
 * there is no auto-approve (§47.3).
 */
interface WorkerAdapter {
    val agentKind: AgentKind

    /** Cheap, cached-by-caller probe: is the worker installed, its version, its verified capability set. */
    suspend fun probe(): WorkerProbe

    /** The audited base capabilities of this backend version, refined by [probe]. */
    fun capabilities(): Set<String>

    suspend fun start(): WorkerResult<Unit>
    suspend fun stop(): WorkerResult<Unit>

    /** Sets the native working directory for the *next* session the worker creates (§47.3: set working directory). */
    suspend fun setWorkingDirectory(path: String): WorkerResult<Unit>

    suspend fun startOrAttach(request: WorkerStartRequest): WorkerResult<WorkerSessionRef>
    suspend fun submit(command: WorkerCommand): WorkerResult<WorkerCommandRef>

    /** Live events for a session; disconnects are surfaced as [WorkerEvent.StreamClosed], never as completion. */
    fun observe(session: WorkerSessionRef): Flow<WorkerEvent>

    /** Authoritative native state — the ONLY source a completion decision may trust after a disconnect. */
    suspend fun readSnapshot(session: WorkerSessionRef): WorkerResult<WorkerSnapshot>
    suspend fun currentModel(session: WorkerSessionRef): WorkerResult<String>
    suspend fun listModels(): WorkerResult<List<String>>
    suspend fun interrupt(session: WorkerSessionRef, reason: String): WorkerResult<Unit>
    suspend fun answerPermission(request: NativePermissionRequest, decision: PermissionDecision): WorkerResult<Unit>
    suspend fun resume(session: WorkerSessionRef, checkpoint: WorkerCheckpointRef?): WorkerResult<WorkerSessionRef>
    suspend fun usageAndLimits(): WorkerResult<String>
}

/**
 * Pure contract rules over [WorkerEvent] streams (spec §8.1.2 "prompt accepted is not completion" and §48.1 "an event
 * stream closing is not proof that the task ended"): a phase may be marked complete only on a terminal native event
 * **and** a validated phase report; everything else either continues or demands a snapshot resync.
 */
object AdapterContractRules {

    /** True only when the native stream produced a genuine terminal completion event. */
    fun isTerminalCompletion(events: List<WorkerEvent>, sessionId: String): Boolean =
        events.any { it is WorkerEvent.Completed && it.sessionId == sessionId && it.terminalStatus == "done" }

    /** A stream that closed without a terminal event must be resynchronized from native state, never assumed done. */
    fun needsResyncAfter(events: List<WorkerEvent>, sessionId: String): Boolean {
        val mine = events.filter { it.sessionId == sessionId }
        val terminal = mine.any { it is WorkerEvent.Completed || it is WorkerEvent.Failed || it is WorkerEvent.Interrupted }
        val closed = mine.lastOrNull() is WorkerEvent.StreamClosed
        return closed && !terminal
    }

    /** A prompt being accepted/queued by the worker's API proves nothing about completion (OpenCode §48.1). */
    fun promptAcceptedIsNotCompletion(events: List<WorkerEvent>): Boolean =
        events.none { it is WorkerEvent.Completed || it is WorkerEvent.Failed }
}
