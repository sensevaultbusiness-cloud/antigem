# AntiGem 2.0.9 — Implementation Map

Feature → implementation → status, with the commit that last touched each area.
**Post-cleanup state (2026-12-26):** the Local AI Hub / ModelHub scope is removed;
the proxy, Build & Test MCP, security and provider hub are kept and wired.
**Post-cleanup CI: [run 51911600365](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51911600365) — success** (go 1m24s; android 28m52s, all steps green).

## Claude Compatibility Proxy (Feature A §3.2 / G-H.1–G-H.3) — KEPT, WIRED

| Component | Files | Status | Commit |
|---|---|---|---|
| Anthropic Messages codec | `agy_ide_bridge/pkg/claudecode/{translate.go,types.go}` | **WIRED** (request/response translation, tool blocks) | pre-existing |
| SSE events | `agy_ide_bridge/pkg/claudecode/sse.go` | **WIRED** (message_start/delta/stop sequence) | pre-existing |
| Per-session token | `agy_ide_bridge/pkg/claudecode/session.go` | **WIRED** (ephemeral hex token) | pre-existing |
| Proxy into pkg/claude | `agy_ide_bridge/pkg/claude/compat.go` | **WIRED** (per-session loopback, auth, live flush) | `19c1f0d` |
| Bridge mux routes | `agy_ide_bridge/main.go` (`/api/claudecode/*`) | **WIRED** | `19c1f0d` |
| Provider `openai_dialect` flag | `agy_ide_bridge/pkg/claude/providers.go` | **WIRED** (accepted in JSON) | `19c1f0d` |
| Per-session env injection | `agy_ide_bridge/pkg/claude/proxyenv.go` | **WIRED** (settings file holds only proxy URL + token) | `19c1f0d` |

## Feature D — Build & Test MCP — KEPT, WIRED

| Component | Files | Status | Commit |
|---|---|---|---|
| 16-tool registry | `agy_ide_bridge/pkg/buildtest/{tools.go,tools_impl.go}` | **WIRED** | pre-existing |
| MCP endpoint (JSON-RPC) | `agy_ide_bridge/pkg/buildtest/mcp.go` | **WIRED** (`POST /api/mcp/build-test`) | `19c1f0d` |
| Workspace restriction | `agy_ide_bridge/pkg/buildtest/tools.go` | **WIRED** (`SetWorkspaceRoot` from `main.go`) | `19c1f0d` |
| Output redaction | `agy_ide_bridge/pkg/buildtest/redact.go` | **WIRED** | `19c1f0d` |

## Feature F — Security — KEPT, WIRED

| Component | Files | Status | Commit |
|---|---|---|---|
| Keystore-backed vault | `app/src/main/java/ai/antigem/data/security/CredentialVault.kt` | **WIRED** (AndroidKeyStore AES-256-GCM on device; in-memory fallback off-device) | `19c1f0d` |
| Secret redaction | `app/src/main/java/ai/antigem/data/security/SecretRedaction.kt` | **WIRED** (into `ClaudeProvidersPage` display paths) | `19c1f0d` |
| Provider keys at rest | `app/src/main/java/ai/antigem/data/agent/claude/LocalProviderRegistration.kt` | **WIRED** (only `vault:` encrypted references; persisted via `LocalProviderRegistry.attach`) | `19c1f0d` |
| Approval gates / audit trail | `app/src/main/java/ai/antigem/data/security/{ConfirmationGates,SecurityAudit}.kt` | **WIRED** (kept; used by their suites) | pre-existing |

## Feature A — Provider Hub — KEPT, WIRED

| Component | Files | Status | Commit |
|---|---|---|---|
| Provider hub model/presets | `app/src/main/java/ai/antigem/data/agent/claude/ProviderHub.kt` | **WIRED** | pre-existing |
| Provider hub flow | `app/src/main/java/ai/antigem/data/agent/claude/ProviderHubFlow.kt` | **WIRED** | pre-existing |
| Add-provider wizard flow | `app/src/main/java/ai/antigem/data/agent/claude/ProviderWizardFlow.kt` | **WIRED** | pre-existing |
| Model-list discovery | `app/src/main/java/ai/antigem/data/agent/claude/HttpModelListDiscoverer.kt` | **WIRED** (injectable `HttpTransport`; `probeProviderEndpoint` connection test) | `c4e3a5b` |
| Provider UI | `app/src/main/java/ai/antigem/ui/claude/ClaudeProvidersPage.kt` | **WIRED** (wizard + redacted display) | `c4e3a5b`+ |
| Shared HTTP transport | `app/src/main/java/ai/antigem/data/modelhub/ModelHubHttp.kt` | **WIRED** (slimmed in the cleanup to `HttpTransport`/`HttpExchange`/`HttpExchangeResult` only) | cleanup `cb7c480` |
| Atomic config writes | `app/src/main/java/ai/antigem/data/remote/AtomicFileWrite.kt` | **WIRED** (used by `AgyPluginService` local `file://` writes) | `c4e3a5b` |

## Feature C — MCP catalog metadata — KEPT

| Component | Files | Status | Commit |
|---|---|---|---|
| Unified MCP catalog (9 required entries) | `app/src/main/java/ai/antigem/data/modelhub/UnifiedMcpCatalog.kt` | **WIRED** (kept; consumed by `McpTransportSupport`) | pre-existing |
| MCP transport support | `app/src/main/java/ai/antigem/data/agent/agy/McpTransportSupport.kt` | **WIRED** (stdio / Streamable HTTP / legacy SSE) | pre-existing |

## Feature E — Project memory — KEPT

| Component | Files | Status | Commit |
|---|---|---|---|
| Project-scoped memory | `app/src/main/java/ai/antigem/data/memory/ProjectScopedMemory.kt` | **WIRED** | pre-existing |
| Memory inspector | `app/src/main/java/ai/antigem/data/memory/ProjectMemoryInspector.kt` | **WIRED** | pre-existing |
| Gateway manifest (A.3) | `app/src/main/java/ai/antigem/data/local/GatewayManifest.kt` | **WIRED** (kept) | pre-existing |

## CI verification — WIRED, proven green post-cleanup by run 51911600365

| Component | Files | Status | Commit |
|---|---|---|---|
| APK verification + artifacts | `.github/workflows/ci.yml` | **WIRED** (apksigner, zipalign, sha256, upload-artifact@v4) | `3ae4693`, `1cb9521` |
| Manual dispatch trigger | `.github/workflows/ci.yml` (`workflow_dispatch:`) | **WIRED** (used to run CI after Actions was re-enabled) | `337fb8a` |

## REMOVED — Local AI Hub / ModelHub scope (2026-12-26 cleanup, commit `cb7c480`)

| Component | Files | Status |
|---|---|---|
| Hub store/discovery (Kotlin) | `data/modelhub/{ModelHubStore,ModelHubRepository,ModelHubSchema,ModelHubRecords,ModelHubReconciler,AndroidModelHubStore,ModelMetadata,SourceConnector,SourceConnectorImpls,ArtifactCompatibilityManifest}.kt` | **REMOVED** (10 files) |
| Hub UI | `ui/homelayout/LocalAiHub*.kt` (12 files) + `LocalChatUi.kt` mount | **REMOVED** |
| Install/download engine (hub-only) | `data/installer/*` (6), `ui/components/DownloadManager.kt`, `data/local/InstallerRecord.kt`, `AntiGemApplication` attach lines | **REMOVED** |
| Fit/licence/runtime-catalog | `data/hostfit/*` (5), `data/licence/LicenseClassifier.kt`, `data/runtime/*` (4) | **REMOVED** |
| Hub security helpers (zero callers) | `data/security/{ArtifactSafety,RuntimeServerSecurity}.kt` | **REMOVED** |
| G-H certification cluster | `data/agent/{AgentCapabilityLevels,AntiGemDeliverableCriteria,CertificationPipeline,ClaudeCodeCompatibilityView,CompatibilityStrategyRules,RequiredTestPrompts}.kt` | **REMOVED** |
| Hub Go API | `agy_ide_bridge/pkg/modelhubapi/` (5 files), `main.go` `/api/modelhub/*` registration | **REMOVED** |
| Hub Go contract | `agy_ide_bridge/pkg/bridgeapi/` (2 files; zero importers) | **REMOVED** |
| Hub-only tests | 36 test files exclusively covering the above | **REMOVED** |
