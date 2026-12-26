package ai.antigem.data.engineering

import ai.antigem.data.engineering.worker.AdapterContractRules
import ai.antigem.data.engineering.worker.NativePermissionRequest
import ai.antigem.data.engineering.worker.PermissionDecision
import ai.antigem.data.engineering.worker.WorkerAdapter
import ai.antigem.data.engineering.worker.WorkerAdapterRegistry
import ai.antigem.data.engineering.worker.WorkerCapability
import ai.antigem.data.engineering.worker.WorkerCommand
import ai.antigem.data.engineering.worker.WorkerCommandRef
import ai.antigem.data.engineering.worker.WorkerEvent
import ai.antigem.data.engineering.worker.WorkerProbe
import ai.antigem.data.engineering.worker.WorkerResult
import ai.antigem.data.engineering.worker.WorkerSessionRef
import ai.antigem.data.engineering.worker.WorkerSnapshot
import ai.antigem.data.engineering.worker.WorkerStartRequest
import ai.antigem.domain.model.AgentKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P04 acceptance (spec §47.3, §8.1, §23.8.3): unsupported operations are explicit `NotSupported` (never silent
 * no-ops), a prompt being accepted is never treated as execution completion, a closed event stream forces a native
 * resync, the registry only answers for registered workers, and every audited capability is a real facade operation.
 */
class WorkerAdapterContractTest {

    /** A test-only adapter: drives the contract mechanics exactly like the real ones, without any backend. */
    private class FakeWorker(override val agentKind: AgentKind, private val installed: Boolean = true) : WorkerAdapter {
        override fun capabilities() = setOf(WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS)
        override suspend fun probe() = WorkerProbe(agentKind, installed, version = "1.2.3", capabilities = capabilities())
        override suspend fun start(): WorkerResult<Unit> = WorkerResult.Ok(Unit)
        override suspend fun stop(): WorkerResult<Unit> = WorkerResult.Ok(Unit)
        override suspend fun setWorkingDirectory(path: String) = WorkerResult.Ok(Unit)
        override suspend fun startOrAttach(request: WorkerStartRequest) =
            WorkerResult.NotSupported(agentKind, "startOrAttach", "not wired in this revision")
        override suspend fun submit(command: WorkerCommand) =
            WorkerResult.NotSupported(agentKind, "submit", "not wired in this revision")
        override fun observe(session: WorkerSessionRef): Flow<WorkerEvent> = emptyFlow()
        override suspend fun readSnapshot(session: WorkerSessionRef) =
            WorkerResult.NotSupported(agentKind, "readSnapshot", "not wired in this revision")
        override suspend fun currentModel(session: WorkerSessionRef) =
            WorkerResult.NotSupported(agentKind, "currentModel", "not wired in this revision")
        override suspend fun listModels() =
            WorkerResult.NotSupported(agentKind, "listModels", "not wired in this revision")
        override suspend fun interrupt(session: WorkerSessionRef, reason: String) = WorkerResult.Ok(Unit)
        override suspend fun answerPermission(request: NativePermissionRequest, decision: PermissionDecision) =
            WorkerResult.NotSupported(agentKind, "answerPermission", "not wired in this revision")
        override suspend fun resume(session: WorkerSessionRef, checkpoint: ai.antigem.data.engineering.worker.WorkerCheckpointRef?) =
            WorkerResult.NotSupported(agentKind, "resume", "not wired in this revision")
        override suspend fun usageAndLimits() =
            WorkerResult.NotSupported(agentKind, "usageAndLimits", "not wired in this revision")
    }

    // 1. the registry answers NotSupported for anything unregistered — never a pretend adapter
    @Test fun unregisteredWorkerIsExplicitNotSupported() {
        val result = WorkerAdapterRegistry.adapterFor(AgentKind.DSH)
        assertTrue(result is WorkerResult.NotSupported)
        assertEquals("adapterFor", (result as WorkerResult.NotSupported).operation)
    }

    // 2. registered adapters probe honestly, including probe failures and uninstalled workers
    @Test fun probeAllPublishesHonestProbes() = runBlocking {
        WorkerAdapterRegistry.register(FakeWorker(AgentKind.OPENCODE, installed = false))
        val probes = WorkerAdapterRegistry.probeAll()
        assertEquals(false, probes[AgentKind.OPENCODE]?.installed)
        assertEquals("1.2.3", probes[AgentKind.OPENCODE]?.version)
        assertEquals(setOf(WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS), probes[AgentKind.OPENCODE]?.capabilities)
        assertEquals(true, WorkerAdapterRegistry.registeredKinds().contains(AgentKind.OPENCODE))
    }

    // 3. prompt accepted is not completion (OpenCode §48.1 / §8.1.2)
    @Test fun promptAcceptedNeverMeansCompleted() {
        val accepted = listOf(
            WorkerEvent.PromptAccepted(WorkerCommandRef("c1", "s1")),
            WorkerEvent.TextDelta("s1", "working…"))
        assertTrue(AdapterContractRules.promptAcceptedIsNotCompletion(accepted))
        assertFalse(AdapterContractRules.isTerminalCompletion(accepted, "s1"))
    }

    // 4. a stream that closed without a terminal event forces a native resync — never assumed done
    @Test fun streamCloseWithoutTerminalEventForcesResync() {
        val closed = listOf(
            WorkerEvent.PromptAccepted(WorkerCommandRef("c1", "s1")),
            WorkerEvent.TextDelta("s1", "partial"),
            WorkerEvent.StreamClosed("s1", unexpected = true))
        assertTrue(AdapterContractRules.needsResyncAfter(closed, "s1"))
        assertFalse(AdapterContractRules.isTerminalCompletion(closed, "s1"))
        // …and a genuine terminal completion needs no resync
        val done = closed + WorkerEvent.Completed("s1", terminalStatus = "done", answer = "…")
        assertTrue(AdapterContractRules.isTerminalCompletion(done, "s1"))
        assertFalse(AdapterContractRules.needsResyncAfter(done, "s1"))
        // a FAILED or INTERRUPTED terminal also settles the stream question
        val failed = closed + WorkerEvent.Failed("s1", reason = "upstream 500")
        assertFalse(AdapterContractRules.needsResyncAfter(failed, "s1"))
    }

    // 5. other sessions' events never decide this session's completion
    @Test fun completionIsSessionScoped() {
        val events = listOf(WorkerEvent.Completed("other", terminalStatus = "done", answer = ""))
        assertFalse(AdapterContractRules.isTerminalCompletion(events, "s1"))
    }

    // 6. audited capability bases are real facade operations: known vocabulary, LOCAL excluded (§48.6)
    @Test fun auditedBasesAreHonestAndLocalIsExcluded() {
        val bases = WorkerAdapterRegistry.AUDITED_BASES
        assertEquals(setOf(AgentKind.OPENCODE, AgentKind.CLAUDE, AgentKind.CODEX, AgentKind.DSH, AgentKind.AGY), bases.keys)
        bases.values.forEach { set ->
            assertTrue("unknown capability advertised: $set", set.all { it in WorkerCapability.ALL })
        }
        // the pinned sets the adapters implement in this revision (drift here = an adapter must change with it)
        assertEquals(setOf(WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.SET_WORKING_DIRECTORY,
            WorkerCapability.INTERRUPT, WorkerCapability.VERSION_METADATA), bases[AgentKind.OPENCODE])
        assertEquals(setOf(WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.SET_WORKING_DIRECTORY,
            WorkerCapability.INTERRUPT, WorkerCapability.NATIVE_APPROVAL_EVENTS, WorkerCapability.QUOTA_USAGE_TELEMETRY), bases[AgentKind.CLAUDE])
        assertEquals(setOf(WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.INTERRUPT,
            WorkerCapability.QUOTA_USAGE_TELEMETRY), bases[AgentKind.CODEX])
        assertEquals(setOf(WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.INTERRUPT,
            WorkerCapability.MODEL_LIST, WorkerCapability.VERSION_METADATA), bases[AgentKind.DSH])
        assertEquals(setOf(WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.INTERRUPT,
            WorkerCapability.QUOTA_USAGE_TELEMETRY), bases[AgentKind.AGY])
    }
}
