# AntiGem 2.0.9 — Implementation Map

Feature → implementation → status, with the commit that last touched each area.

## Feature G — Universal Model Discovery

| Component | Files | Status | Commit |
|---|---|---|---|
| Source connectors (6 sources, real APIs) | `app/src/main/java/ai/antigem/data/modelhub/SourceConnectorImpls.kt` | **WIRED** (real HTTP, pagination, auth, honest limitations) | `c4e3a5b` |
| HTTP transport abstraction | `app/src/main/java/ai/antigem/data/modelhub/ModelHubHttp.kt` | **WIRED** (UrlHttpTransport in production; injectable for tests) | `c4e3a5b` |
| SourceConnector interface | `app/src/main/java/ai/antigem/data/modelhub/SourceConnector.kt` | **WIRED** (+ `downloadUrl(repoId, filePath, revision)`) | `c4e3a5b` |
| ModelHub persistence (Kotlin) | `app/src/main/java/ai/antigem/data/modelhub/AndroidModelHubStore.kt` | **WIRED** (SQLite; `select()` fixed to `rawQuery` in `19c1f0d`) | `19c1f0d` |
| ModelHub persistence (Go bridge) | `agy_ide_bridge/pkg/modelhubapi/hubservice.go` | **WIRED** (NewRealService; persisted tasks/sources under `<home>/modelhub`) | `c4e3a5b` |
| Bridge API routes | `agy_ide_bridge/pkg/modelhubapi/modelhubapi.go` | **WIRED** (registered in `main.go`) | `c4e3a5b` |

## Feature G §9 — Downloads & Installs

| Component | Files | Status | Commit |
|---|---|---|---|
| DownloadManager (.part/resume/verify/promote) | `app/src/main/java/ai/antigem/ui/components/DownloadManager.kt` | **WIRED** (Range resume, SHA-256 verify, atomic promote, rollback; progress persisted) | `c4e3a5b` |
| InstallStateStore | `app/src/main/java/ai/antigem/data/installer/InstallStateStore.kt` | **WIRED** (JSON persistence, attached at startup) | `c4e3a5b` |
| FileInstallEngine | `app/src/main/java/ai/antigem/data/installer/FileInstallEngine.kt` | **WIRED** (digest fail-closed, idempotent) | pre-existing |
| Go resumable downloads | `agy_ide_bridge/pkg/modelhubapi/hubservice.go` | **WIRED** (atomic `writeTask` fix in `ce77810`) | `ce77810` |
| Local AI Hub download UI | `app/src/main/java/ai/antigem/ui/homelayout/LocalAiHubController.kt` | **WIRED** (single-worker control, crash-safe status) | `19c1f0d`+`ce77810` |
| Local AI Hub panel | `app/src/main/java/ai/antigem/ui/homelayout/LocalAiHubPanel.kt` | **WIRED** (all 8 tabs from the real store) | `19c1f0d` |
| Navigation dispatcher (8 tabs) | `app/src/main/java/ai/antigem/ui/homelayout/LocalAiHubNavigationDispatcher.kt` | **WIRED** | pre-existing |

## Feature G-H — Claude Code Compatibility Layer

| Component | Files | Status | Commit |
|---|---|---|---|
| Anthropic Messages codec | `agy_ide_bridge/pkg/claudecode/{translate.go,types.go}` | **WIRED** (request/response translation, tool blocks) | pre-existing |
| SSE events | `agy_ide_bridge/pkg/claudecode/sse.go` | **WIRED** (message_start/delta/stop sequence) | pre-existing |
| Per-session token | `agy_ide_bridge/pkg/claudecode/session.go` | **WIRED** (ephemeral hex token) | pre-existing |
| Proxy into pkg/claude | `agy_ide_bridge/pkg/claude/compat.go` | **WIRED** (per-session loopback, auth, live flush) | `19c1f0d` |
| Bridge mux routes | `agy_ide_bridge/main.go` (`/api/claudecode/*`) | **WIRED** | `19c1f0d` |
| Provider `openai_dialect` flag | `agy_ide_bridge/pkg/claude/providers.go` | **WIRED** (accepted in JSON) | `19c1f0d` |

## Feature D — Build & Test MCP

| Component | Files | Status | Commit |
|---|---|---|---|
| 16-tool registry | `agy_ide_bridge/pkg/buildtest/{tools.go,tools_impl.go}` | **WIRED** | pre-existing |
| MCP endpoint (JSON-RPC) | `agy_ide_bridge/pkg/buildtest/mcp.go` | **WIRED** (`POST /api/mcp/build-test`) | `19c1f0d` |
| Workspace restriction | `agy_ide_bridge/pkg/buildtest/tools.go` | **WIRED** (`SetWorkspaceRoot` from `main.go`) | `19c1f0d` |
| Output redaction | `agy_ide_bridge/pkg/buildtest/redact.go` | **WIRED** | `19c1f0d` |

## Feature F — Security

| Component | Files | Status | Commit |
|---|---|---|---|
| Keystore-backed vault | `app/src/main/java/ai/antigem/data/security/CredentialVault.kt` | **WIRED** (AndroidKeyStore AES-256-GCM on device; in-memory fallback off-device) | `19c1f0d` |
| Secret redaction | `app/src/main/java/ai/antigem/data/security/SecretRedaction.kt` | **WIRED** (into `ClaudeProvidersPage` display paths) | `19c1f0d` |
| Provider keys at rest | `app/src/main/java/ai/antigem/data/agent/claude/LocalProviderRegistration.kt` | **WIRED** (only `vault:` encrypted references) | `19c1f0d` |

## Runtime matrix (single source of truth)

| Component | Files | Status | Commit |
|---|---|---|---|
| RuntimeCatalog | `app/src/main/java/ai/antigem/data/runtime/RuntimeCatalog.kt` | **WIRED** (9 runtimes; RUNTIME_SELECTION and RUNTIME_ADAPTERS are projections) | `19c1f0d` |

## CI verification

| Component | Files | Status | Commit |
|---|---|---|---|
| APK verification + artifacts | `.github/workflows/ci.yml` | **WIRED** (apksigner, zipalign, sha256, upload-artifact@v4) | `3ae4693` |
