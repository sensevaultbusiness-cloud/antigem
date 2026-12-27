package ai.antigem.data.engineering.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The Engineering Assistant's durable domain contracts (spec §20, §58) — pure, serializable, versioned. Every entity is
 * persisted by [ai.antigem.data.engineering.store.EngineeringStore]; migrations are additive, and an unknown schema
 * version never erases data. **No entity carries a secret**: provider credentials stay in the worker agents' own
 * stores; these models hold only opaque route references and safe display labels (§6.4, §58).
 *
 * Terminology (spec §1.1) is normative here: `workerAgent` is an existing agent runtime, `workerModelIdentity` is the
 * exact model inside it, `credentialRef` is an opaque agent-owned reference.
 */

/** Bump only additively; [ai.antigem.data.engineering.store.EngineeringStore] migrates forward, never down. */
const val ENGINEERING_SCHEMA_VERSION = 1

// ------------------------------------------------------------------ states (spec §52.1, §7.2, §53.2, §9.3)

/** The run lifecycle (§52.1). `COMPLETED` only when every non-waived requirement is VERIFIED. */
object RunStatus {
    const val DRAFT = "DRAFT"
    const val PREFLIGHT = "PREFLIGHT"
    const val BINDING = "BINDING"
    const val SPEC_DIGEST = "SPEC_DIGEST"
    const val REPO_DISCOVERY = "REPO_DISCOVERY"
    const val REQUIREMENT_MAPPING = "REQUIREMENT_MAPPING"
    const val READY = "READY"
    const val RUNNING_PHASE = "RUNNING_PHASE"
    const val PHASE_VERIFY = "PHASE_VERIFY"
    const val PHASE_REVIEW = "PHASE_REVIEW"
    const val NEXT_PHASE_DECISION = "NEXT_PHASE_DECISION"
    const val COMPLETED = "COMPLETED"
    const val PAUSED_USER_INPUT = "PAUSED_USER_INPUT"
    const val PAUSED_APPROVAL = "PAUSED_APPROVAL"
    const val PAUSED_MODEL_ROUTE = "PAUSED_MODEL_ROUTE"
    const val PAUSED_WORKER_UNAVAILABLE = "PAUSED_WORKER_UNAVAILABLE"
    const val PAUSED_ENVIRONMENT = "PAUSED_ENVIRONMENT"
    const val PAUSED_SOURCE_INCOMPLETE = "PAUSED_SOURCE_INCOMPLETE"
    const val BLOCKED_SECURITY = "BLOCKED_SECURITY"
    const val BLOCKED_CONFLICT = "BLOCKED_CONFLICT"
    const val FAILED_RECOVERABLE = "FAILED_RECOVERABLE"
    const val FAILED_TERMINAL = "FAILED_TERMINAL"
    const val CANCELLED = "CANCELLED"
}

/** Requirement status ladder (§51.1). A requirement never disappears; it is closed only with evidence or a waiver. */
object RequirementStatus {
    const val UNMAPPED = "UNMAPPED"
    const val MAPPED = "MAPPED"
    const val IN_PROGRESS = "IN_PROGRESS"
    const val IMPLEMENTED = "IMPLEMENTED"
    const val VERIFIED = "VERIFIED"
    const val BLOCKED = "BLOCKED"
    const val WAIVED_BY_USER = "WAIVED_BY_USER"
}

/** Phase states (§9.3 work-unit view). */
object PhaseStatus {
    const val PENDING = "PENDING"
    const val READY = "READY"
    const val RUNNING = "RUNNING"
    const val VERIFYING = "VERIFYING"
    const val REVIEWING = "REVIEWING"
    const val COMPLETED = "COMPLETED"
    const val BLOCKED = "BLOCKED"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"
    const val NOT_APPLICABLE = "NOT_APPLICABLE"
}

/** Provider-route status states (§7.2). `UNKNOWN` is a valid state, not a bug. */
object RouteStatus {
    const val HEALTHY = "HEALTHY"
    const val DEGRADED = "DEGRADED"
    const val RATE_LIMITED = "RATE_LIMITED"
    const val QUOTA_EXHAUSTED = "QUOTA_EXHAUSTED"
    const val AUTH_REQUIRED = "AUTH_REQUIRED"
    const val NETWORK_ERROR = "NETWORK_ERROR"
    const val MODEL_UNAVAILABLE = "MODEL_UNAVAILABLE"
    const val PROVIDER_OUTAGE = "PROVIDER_OUTAGE"
    const val SPEND_CAP_REACHED = "SPEND_CAP_REACHED"
    const val UNKNOWN = "UNKNOWN"
    const val DISABLED = "DISABLED"
}

/** Typed review outcomes for the durable [ReviewAttempt] record (§53.2 — same vocabulary as the Teams review gate). */
object ReviewAttemptOutcome {
    const val PASS = "PASS"
    const val ISSUES = "ISSUES"
    const val REVIEW_UNAVAILABLE = "REVIEW_UNAVAILABLE"
    const val REVIEW_TIMEOUT = "REVIEW_TIMEOUT"
    const val REVIEW_INTERRUPTED = "REVIEW_INTERRUPTED"
    const val INVALID_RESPONSE = "INVALID_RESPONSE"
    const val INSUFFICIENT_EVIDENCE = "INSUFFICIENT_EVIDENCE"
}

/** Evidence levels, weakest to strongest (§51.2) — a requirement closes as VERIFIED only on real acceptance checks. */
object EvidenceLevel {
    const val WORKER_SELF_REPORT = "WORKER_SELF_REPORT"
    const val FILE_DIFF = "FILE_DIFF"
    const val COMMAND_EXIT = "COMMAND_EXIT"
    const val TEST_RESULT = "TEST_RESULT"
    const val BUILD_ARTIFACT = "BUILD_ARTIFACT"
    const val INDEPENDENT_REVIEW = "INDEPENDENT_REVIEW"
    const val DEVICE_ACCEPTANCE = "DEVICE_ACCEPTANCE"
}

/** Autonomy levels (§10). */
object AutonomyLevel {
    const val SUPERVISED = "SUPERVISED"
    const val BALANCED = "BALANCED"
    const val TRUSTED_PROJECT = "TRUSTED_PROJECT"
    const val HIGH_AUTONOMY = "HIGH_AUTONOMY"
}

/** Submodule completeness contract (§43.2.1). */
object SubmoduleState {
    const val BLOCKED_MISSING_SUBMODULES = "BLOCKED_MISSING_SUBMODULES"
    const val SUBMODULES_INITIALIZED = "SUBMODULES_INITIALIZED"
    const val SUBMODULES_MISMATCH = "SUBMODULES_MISMATCH"
    const val UNKNOWN = "UNKNOWN"
}

/** Source kinds (§5.1). */
object SourceKind {
    const val LOCAL_FOLDER = "LOCAL_FOLDER"
    const val ZIP_ARCHIVE = "ZIP_ARCHIVE"
    const val GIT_REPOSITORY = "GIT_REPOSITORY"
    const val EXISTING_WORKSPACE = "EXISTING_WORKSPACE"
    const val SPEC_ONLY_NEW_PROJECT = "SPEC_ONLY_NEW_PROJECT"
}

// ------------------------------------------------------------------ profile (§5.1, §20.1, §50.1)

/** The selected specification document: SAF URI metadata plus the immutable app-managed snapshot (§5.3). */
@Serializable
data class SpecDocumentRef(
    /** The original SAF `content://` URI the user picked (metadata only; the worker gets [importedPath]). */
    @SerialName("uri") val uri: String = "",
    @SerialName("display_name") val displayName: String = "",
    @SerialName("mime_type") val mimeType: String = "",
    @SerialName("size_bytes") val sizeBytes: Long = 0,
    /** Ordinary filesystem path of the immutable staged copy the Worker Model reads (never the raw content URI). */
    @SerialName("imported_path") val importedPath: String = "",
    @SerialName("sha256") val sha256: String = "",
    /** 0 = nothing staged yet; the first bound snapshot becomes 1 (§20.1's `spec-r3.md` convention). */
    @SerialName("revision") val revision: Int = 0,
    @SerialName("last_read_at") val lastReadAt: Long = 0,
    /** False when the persisted grant could not be taken: the profile must ask for re-selection after restart (§50.2). */
    @SerialName("grant_persisted") val grantPersisted: Boolean = false
)

/** The bound source project (§5.1, §50.1). The workspace path is the worker-readable Linux root, not Downloads. */
@Serializable
data class SourceRef(
    @SerialName("kind") val kind: String = SourceKind.EXISTING_WORKSPACE,
    @SerialName("uri") val uri: String = "",
    @SerialName("repo_url") val repoUrl: String = "",
    @SerialName("branch") val branch: String = "",
    @SerialName("revision") val revision: String = "",
    @SerialName("dirty") val dirty: Boolean = false,
    @SerialName("workspace_path") val workspacePath: String = "",
    @SerialName("archive_sha256") val archiveSha256: String = "",
    @SerialName("size_bytes") val sizeBytes: Long = 0,
    /** §43.2.1 contract, probed at binding time; `BLOCKED_MISSING_SUBMODULES` blocks full-APK build preflight. */
    @SerialName("submodule_state") val submoduleState: String = SubmoduleState.UNKNOWN,
    @SerialName("gitlink_provenance") val gitlinkProvenance: Map<String, String> = emptyMap()
)

@Serializable
data class OutputRef(
    /** SAF tree URI for the user's chosen output folder (normally Downloads); persisted grant required to export (§5.3). */
    @SerialName("tree_uri") val treeUri: String = "",
    @SerialName("relative_dir") val relativeDir: String = "",
    @SerialName("grant_persisted") val grantPersisted: Boolean = false
)

@Serializable
data class EngineeringProjectProfile(
    @SerialName("project_id") val projectId: String,
    @SerialName("title") val title: String,
    @SerialName("description") val description: String = "",
    @SerialName("goal") val goal: String = "",
    @SerialName("spec_document") val specDocument: SpecDocumentRef = SpecDocumentRef(),
    @SerialName("source") val source: SourceRef = SourceRef(),
    @SerialName("output") val output: OutputRef = OutputRef(),
    /** Target artifacts: APK, AAB, WEB_BUILD, FLUTTER_BUNDLE, RN_BUNDLE, IPA_REMOTE_ONLY, DESKTOP_REMOTE_ONLY (§5.1). */
    @SerialName("targets") val targets: List<String> = emptyList(),
    @SerialName("framework_hints") val frameworkHints: List<String> = emptyList(),
    /** Preferred Worker Agent (§8.4) — a saved preference, never a provider moved into AntiGem. */
    @SerialName("preferred_agent") val preferredAgent: String = "",
    @SerialName("model_policy_id") val modelPolicyId: String = "",
    @SerialName("autonomy") val autonomy: String = AutonomyLevel.BALANCED,
    @SerialName("acceptance_criteria") val acceptanceCriteria: List<String> = emptyList(),
    @SerialName("instructions_path") val instructionsPath: String = "",
    @SerialName("created_at") val createdAt: Long = 0,
    @SerialName("updated_at") val updatedAt: Long = 0,
    @SerialName("profile_revision") val profileRevision: Int = 1,
    @SerialName("active") val active: Boolean = true,
    @SerialName("schema_version") val schemaVersion: Int = ENGINEERING_SCHEMA_VERSION
)

// ------------------------------------------------------------------ model policy (§6, §20.2, §49.1)

/** One exact provider route as the worker agent itself reports it (§6.2): identity, never a display-name guess. */
@Serializable
data class ModelRouteRef(
    /** Worker Agent kind: OPENCODE, CLAUDE, CODEX, AGY, DSH (§1.1). */
    @SerialName("agent_kind") val agentKind: String,
    /** The worker agent's own route/session-model id when it exposes one; empty when identity is read back at runtime. */
    @SerialName("route_id") val routeId: String = "",
    @SerialName("provider_id") val providerId: String,
    @SerialName("provider_model_id") val providerModelId: String,
    /** Opaque credential/account label the worker owns (metadata only — never a key, token or secret). */
    @SerialName("credential_ref") val credentialRef: String = "",
    /** Only set when the user verified two provider ids are the same model; names never imply equivalence (§6.2). */
    @SerialName("verified_canonical_id") val verifiedCanonicalId: String = ""
)

@Serializable
data class TaskModelPolicy(
    @SerialName("policy_id") val policyId: String,
    /** Task category (§6.1): ARCHITECTURE, ANDROID_IMPLEMENTATION, BUG_FIX, SECURITY_AUDIT, … */
    @SerialName("task_type") val taskType: String,
    @SerialName("preferred_route") val preferredRoute: ModelRouteRef,
    /** Same-exact-model routes only (§6.3/§49.2): failover may walk this list and nothing else. */
    @SerialName("same_model_routes") val sameModelRoutes: List<ModelRouteRef> = emptyList(),
    @SerialName("allowed_alternatives") val allowedAlternatives: List<ModelRouteRef> = emptyList(),
    @SerialName("strict_same_model") val strictSameModel: Boolean = true,
    @SerialName("max_attempts") val maxAttempts: Int = 3,
    @SerialName("effort") val effort: String = "",
    @SerialName("priority") val priority: Int = 0,
    @SerialName("version") val version: Int = 1
)

// ------------------------------------------------------------------ run, phases, requirements (§51, §52, §58)

@Serializable
data class EngineeringRun(
    @SerialName("run_id") val runId: String,
    @SerialName("project_id") val projectId: String,
    @SerialName("status") val status: String = RunStatus.DRAFT,
    @SerialName("active_phase") val activePhase: String? = null,
    /** Idempotency key for duplicate start taps (§55.2): one Run button press ⇒ one active run. */
    @SerialName("start_generation") val startGeneration: Int = 0,
    @SerialName("worker_kind") val workerKind: String = "",
    @SerialName("worker_session_id") val workerSessionId: String? = null,
    @SerialName("model_policy_version") val modelPolicyVersion: Int = 1,
    @SerialName("started_at") val startedAt: Long = 0,
    @SerialName("updated_at") val updatedAt: Long = 0,
    @SerialName("finished_at") val finishedAt: Long? = null,
    @SerialName("checkpoint_id") val checkpointId: String? = null,
    /** Last native event cursor/snapshot reference for reconnect-resync (§48.1). */
    @SerialName("last_event_cursor") val lastEventCursor: String? = null,
    @SerialName("error_class") val errorClass: String? = null
)

@Serializable
data class EngineeringPhase(
    @SerialName("phase_id") val phaseId: String,
    @SerialName("order") val order: Int,
    @SerialName("status") val status: String = PhaseStatus.PENDING,
    @SerialName("dependencies") val dependencies: List<String> = emptyList(),
    /** Linked Teams task ids (§47.2): Teams stays the task system; the phase is only a thin overlay. */
    @SerialName("team_task_ids") val teamTaskIds: List<String> = emptyList(),
    @SerialName("checkpoint_id") val checkpointId: String? = null,
    @SerialName("requirement_ids") val requirementIds: List<String> = emptyList(),
    @SerialName("worker_session_id") val workerSessionId: String? = null,
    @SerialName("boundary_policy") val boundaryPolicy: String = "AUTO_CONTINUE_ON_ACCEPTANCE",
    @SerialName("started_at") val startedAt: Long? = null,
    @SerialName("ended_at") val endedAt: Long? = null,
    /** Path/URI of the validated phase report artifact (§51.3); missing ⇒ the phase stays open. */
    @SerialName("report_artifact_ref") val reportArtifactRef: String? = null
)

/** The no-loss specification mirror (§51.1): every requirement keeps its own immutable id through deduplication. */
@Serializable
data class RequirementRecord(
    @SerialName("requirement_id") val requirementId: String,
    @SerialName("source_sha256") val sourceSha256: String,
    @SerialName("section_anchor") val sectionAnchor: String,
    @SerialName("normalized_requirement") val normalizedRequirement: String,
    @SerialName("category") val category: String = "",
    @SerialName("priority") val priority: String = "",
    @SerialName("dependency_ids") val dependencyIds: List<String> = emptyList(),
    @SerialName("affected_modules") val affectedModules: List<String> = emptyList(),
    @SerialName("acceptance_criteria") val acceptanceCriteria: String = "",
    @SerialName("evidence_type") val evidenceType: String = EvidenceLevel.WORKER_SELF_REPORT,
    @SerialName("phase_id") val phaseId: String? = null,
    @SerialName("worker_agent") val workerAgent: String = "",
    @SerialName("worker_model_identity") val workerModelIdentity: String = "",
    @SerialName("status") val status: String = RequirementStatus.UNMAPPED,
    /** evidence artifact ref → its SHA-256 (§51.2: evidence is referenced and hashed, never inlined). */
    @SerialName("evidence_refs") val evidenceRefs: Map<String, String> = emptyMap(),
    @SerialName("reviewer_outcome") val reviewerOutcome: String? = null,
    @SerialName("reviewer_at") val reviewerAt: Long? = null,
    @SerialName("waiver_rationale") val waiverRationale: String? = null
)

// ------------------------------------------------------------------ observations (§7, §20.3, §58)

@Serializable
data class WorkerObservation(
    @SerialName("agent_kind") val agentKind: String,
    @SerialName("agent_version") val agentVersion: String = "",
    @SerialName("native_state") val nativeState: String = "",
    @SerialName("model_identity") val modelIdentity: String = "",
    @SerialName("model_identity_verified") val modelIdentityVerified: Boolean = false,
    @SerialName("host") val host: String = "",
    @SerialName("capabilities") val capabilities: List<String> = emptyList(),
    @SerialName("last_seen_at") val lastSeenAt: Long = 0,
    @SerialName("evidence_source") val evidenceSource: String = ""
)

@Serializable
data class ProviderRouteObservation(
    @SerialName("route_id") val routeId: String,
    @SerialName("agent_kind") val agentKind: String,
    @SerialName("provider_id") val providerId: String = "",
    @SerialName("provider_model_id") val providerModelId: String = "",
    /** Opaque label only (§6.4/§7.1): never a token, key or cookie value. */
    @SerialName("credential_ref") val credentialRef: String = "",
    @SerialName("status") val status: String = RouteStatus.UNKNOWN,
    @SerialName("last_error_class") val lastErrorClass: String? = null,
    @SerialName("retry_after") val retryAfter: Long? = null,
    @SerialName("observed_at") val observedAt: Long = 0,
    @SerialName("telemetry_source") val telemetrySource: String = "",
    @SerialName("confidence") val confidence: String = "UNKNOWN"
)

// ------------------------------------------------------------------ evidence, approvals, review attempts (§16, §58)

@Serializable
data class EvidenceArtifact(
    @SerialName("artifact_id") val artifactId: String,
    @SerialName("kind") val kind: String,
    @SerialName("path") val path: String,
    @SerialName("sha256") val sha256: String = "",
    @SerialName("size_bytes") val sizeBytes: Long = 0,
    @SerialName("command_ref") val commandRef: String = "",
    @SerialName("source_run_id") val sourceRunId: String = "",
    @SerialName("source_phase_id") val sourcePhaseId: String? = null,
    @SerialName("source_requirement_id") val sourceRequirementId: String? = null,
    @SerialName("retention") val retention: String = "RUN"
)

@Serializable
data class ApprovalRequest(
    @SerialName("request_id") val requestId: String,
    @SerialName("action_type") val actionType: String,
    @SerialName("scope") val scope: String,
    @SerialName("reason") val reason: String = "",
    @SerialName("risk_tier") val riskTier: String = "UNKNOWN",
    /** Reference to the native worker/tool approval this mirrors (§3.9): the Assistant can never bypass it. */
    @SerialName("native_ref") val nativeRef: String? = null,
    @SerialName("decision") val decision: String? = null,
    @SerialName("decided_by") val decidedBy: String? = null,
    @SerialName("decided_at") val decidedAt: Long? = null,
    @SerialName("created_at") val createdAt: Long = 0
)

/** The durable Teams-review evidence (§53.2): reviewer identity, outcome and parse state per attempt. */
@Serializable
data class ReviewAttempt(
    @SerialName("attempt_id") val attemptId: String,
    @SerialName("task_id") val taskId: String,
    @SerialName("reviewer_id") val reviewerId: String,
    @SerialName("reviewer_session") val reviewerSession: String? = null,
    @SerialName("model_identity") val modelIdentity: String = "",
    /** One of [ReviewAttemptOutcome]; never synthesized from a failed turn. */
    @SerialName("outcome") val outcome: String,
    @SerialName("parse_state") val parseState: String = "",
    /** Bounded raw answer tail for audit; redacted upstream by the redaction policy. */
    @SerialName("raw_text") val rawText: String = "",
    @SerialName("evidence_refs") val evidenceRefs: List<String> = emptyList(),
    @SerialName("at") val at: Long = 0
)

// ------------------------------------------------------------------ store documents (§14.1, §20.4)

/** Everything belonging to one run in one atomically written document: phases, requirements and evidence move together. */
@Serializable
data class EngineeringRunDocument(
    @SerialName("schema_version") val schemaVersion: Int = ENGINEERING_SCHEMA_VERSION,
    @SerialName("run") val run: EngineeringRun,
    @SerialName("phases") val phases: List<EngineeringPhase> = emptyList(),
    @SerialName("requirements") val requirements: List<RequirementRecord> = emptyList(),
    @SerialName("evidence") val evidence: List<EvidenceArtifact> = emptyList(),
    @SerialName("review_attempts") val reviewAttempts: List<ReviewAttempt> = emptyList(),
    /** EGM review reports attached to phases (§P09). */
    @SerialName("egm_reviews") val egmReviews: List<EgmPhaseReview> = emptyList()
)

@Serializable
data class EngineeringProfileDocument(
    @SerialName("schema_version") val schemaVersion: Int = ENGINEERING_SCHEMA_VERSION,
    @SerialName("profiles") val profiles: List<EngineeringProjectProfile> = emptyList(),
    @SerialName("model_policies") val modelPolicies: List<TaskModelPolicy> = emptyList()
)

@Serializable
data class EngineeringObservationDocument(
    @SerialName("schema_version") val schemaVersion: Int = ENGINEERING_SCHEMA_VERSION,
    @SerialName("workers") val workers: List<WorkerObservation> = emptyList(),
    @SerialName("provider_routes") val providerRoutes: List<ProviderRouteObservation> = emptyList()
)

@Serializable
data class EngineeringApprovalDocument(
    @SerialName("schema_version") val schemaVersion: Int = ENGINEERING_SCHEMA_VERSION,
    @SerialName("requests") val requests: List<ApprovalRequest> = emptyList()
)
