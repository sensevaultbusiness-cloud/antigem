package ai.antigem.data.engineering.worker

import ai.antigem.domain.model.AgentKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The registry of per-agent [WorkerAdapter]s (spec §47.1 `WorkerAdapterRegistry`). The app registers the five real
 * adapters at startup; lookups answer `NotSupported` for anything unregistered instead of pretending (§8.1). The
 * audited base capability sets below encode what each *existing* backend genuinely exposes today (spec §3.2 audit +
 * §48 per-version notes) — probes refine them at runtime, they are never inflated.
 */
object WorkerAdapterRegistry {

    /**
     * The capability set each adapter **actually drives through this facade in the current revision** — the audit of
     * the existing backend surfaces (spec §3.2, §48) minus everything not yet wired. A capability may be advertised
     * only when the adapter implements its typed operation and the app suite compiles it (§8.1: a UI control may not
     * claim an untested capability). Session-flow operations (startOrAttach/submit/observe/snapshot) land with the
     * run-controller integration and are NotSupported until then; probes may shrink, never inflate, these sets.
     */
    val AUDITED_BASES: Map<AgentKind, Set<String>> = mapOf(
        AgentKind.OPENCODE to setOf(
            WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.SET_WORKING_DIRECTORY,
            WorkerCapability.INTERRUPT, WorkerCapability.VERSION_METADATA),
        AgentKind.CLAUDE to setOf(
            WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.SET_WORKING_DIRECTORY,
            WorkerCapability.INTERRUPT, WorkerCapability.NATIVE_APPROVAL_EVENTS, WorkerCapability.QUOTA_USAGE_TELEMETRY),
        AgentKind.CODEX to setOf(
            WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.INTERRUPT,
            WorkerCapability.QUOTA_USAGE_TELEMETRY),
        AgentKind.DSH to setOf(
            WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.INTERRUPT,
            WorkerCapability.MODEL_LIST, WorkerCapability.VERSION_METADATA),
        AgentKind.AGY to setOf(
            WorkerCapability.LAUNCH, WorkerCapability.PROCESS_STATUS, WorkerCapability.INTERRUPT,
            WorkerCapability.QUOTA_USAGE_TELEMETRY)
        // LOCAL (the legacy LiteRT chat adapter) is deliberately absent: §48.6 excludes it from worker choice.
    )

    private val adapters = LinkedHashMap<AgentKind, WorkerAdapter>()

    private val _probes = MutableStateFlow<Map<AgentKind, WorkerProbe>>(emptyMap())

    /** Latest probe per agent (UI/ledger view); empty until probed. */
    val probes: StateFlow<Map<AgentKind, WorkerProbe>> = _probes.asStateFlow()

    fun register(adapter: WorkerAdapter) {
        adapters[adapter.agentKind] = adapter
    }

    fun adapterFor(kind: AgentKind): WorkerResult<WorkerAdapter> =
        adapters[kind]?.let { WorkerResult.Ok(it) }
            ?: WorkerResult.NotSupported(kind, "adapterFor", "no ${kind.name} worker adapter is registered")

    fun registeredKinds(): Set<AgentKind> = adapters.keys.toSet()

    /** Probes every registered adapter once and publishes the honest capability picture (§8.1.2). */
    suspend fun probeAll(): Map<AgentKind, WorkerProbe> {
        val found = LinkedHashMap<AgentKind, WorkerProbe>()
        adapters.values.forEach { a ->
            found[a.agentKind] = try {
                a.probe()
            } catch (e: Exception) {
                WorkerProbe(a.agentKind, installed = false, notes = listOf("probe failed: ${e.message ?: e.javaClass.simpleName}"))
            }
        }
        _probes.value = found
        return found
    }

    /** The audited base for an agent, used to initialize expectations before a probe narrows it. */
    fun auditedBase(kind: AgentKind): Set<String> = AUDITED_BASES[kind] ?: emptySet()
}
