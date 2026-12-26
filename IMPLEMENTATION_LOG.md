# AntiGem 2.0.9 — Implementation Log

Chronological record of the Stage 0 closure batches. Every entry cites the commit SHA
and the CI run that verified it.

---

## Commit `c4e3a5b` — Batch 1: real HTTP discovery, resumable downloads, persistent hub state

**Push:** 2026-12-25 | **CI:** [run 51691058924](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51691058924) — **success** (go 1m24s; android 24m9s: Unit tests + Debug APK + Release APK all green)

**Changed:**

1. **SourceConnectorImpls.kt rewritten** over an injectable `HttpTransport` (`ModelHubHttp.kt`, new): Hugging Face Hub search with Link-cursor pagination, model details (sha revision, licence tags, gating) and the tree API with real sizes and LFS sha256; ModelScope documented OpenAPI (page_number/page_size<=50, domain-scoped tokens); Unsloth = the official `unsloth` HF organization; Ollama = identifier-based with its documented limitation reported (no invented search API); GitHub Releases assets with real sizes + sha256 digests; user URL import with SSRF/scheme validation. No hardcoded model lists, sizes, hashes or dates remain (spec §0.4/§0.9).
2. **Go bridge `/api/modelhub/*`** now serves `NewRealService` (new `hubservice.go`): live sources, per-source partial errors, resumable Range `.part` downloads, SHA-256 verify, atomic promote, persisted tasks/sources under `<home>/modelhub`, honest not-implemented errors for pairing/runtimes/certification. The memory service stays as the API-layer test double.
3. **DownloadManager (Kotlin) rewritten**: real `download()` — `.part` streaming, Range resume, size and checksum verification, locally computed hash when the source published none, atomic promote, cancellation; rollback deletes the promoted files; `progressStore` persists to a file (attached at app startup).
4. **InstallStateStore + LocalProviderRegistry**: attach()-based JSON persistence wired in `AntiGemApplication`.
5. **testProviderConnection**: real minimal HTTP probe (`probeProviderEndpoint`) with injectable prober; `HttpModelListDiscoverer` wired into production (`ClaudeProvidersPage`, off the main thread).

**Tests:** 50 Kotlin tests green in a standalone kotlinc+junit harness against recorded real wire payloads; full bridge `go test ./...` green locally; 7 new Go httptest tests for the real service; live smoke against the real Hub/ModelScope/Unsloth APIs (real pagination, sizes: 2479595264 B BF16 GGUF, LFS sha256 `f5d05e90d179…`).

---

## Commit `19c1f0d` — Batch 2: Claude compatibility proxy wired, Build&Test MCP exposed, Local AI Hub wired to real store, keystore-backed vault

**Push:** 2026-12-25 | **CI:** [run 51731989907](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51731989907) — **failure** (2 races, fixed in `ce77810`)

**Changed:**

1. **Claude compatibility proxy (Blocker 3)**: `pkg/claude/compat.go` (new) — per-session loopback translation proxy built from `pkg/claudecode` (proxy/translate/sse/session): Claude Code speaks Anthropic Messages to a `127.0.0.1` listener guarded by the session's ephemeral token (Bearer/x-api-key, constant-time), the proxy translates to OpenAI Chat Completions for the provider's endpoint (real HTTP backend, provider key stays server-side) and streams the answer back as live, flushed Anthropic SSE events. Chats on an `openai_dialect` provider spawn with `ANTHROPIC_BASE_URL`/`AUTH_TOKEN` pointing at their proxy via a per-session 0600 settings file (the provider's real key is never written). Bridge mux: `GET /api/claudecode/health`, `GET /api/claudecode/sessions` (no tokens), `POST /api/claudecode/{token}/v1/messages`. 7 new Go tests.
2. **Build & Test MCP**: `pkg/buildtest/mcp.go` (new) — JSON-RPC 2.0 endpoint at `POST /api/mcp/build-test` over the 16-tool registry with per-tool `inputSchema`; `SetWorkspaceRoot(cfg.WorkspaceDir)` confines tools to the workspace (absolute paths outside it rejected); tool outputs pass secret redaction (`redact.go`, new). 5 new tests.
3. **Runtime matrix dedup**: `data/runtime/RuntimeCatalog.kt` (new) — single source of truth; `RUNTIME_SELECTION` and `RUNTIME_ADAPTERS` are projections (9 runtimes; the Ollama selection-vs-adapter format difference preserved explicitly). 4 new tests.
4. **Local AI Hub wired**: `AndroidModelHubStore.select()` fixed to `rawQuery` (the old `query(table=full SQL)` could never run on-device); `LocalAiHubController` (new) maps all 8 tab lists from the persisted store and runs the real `DownloadManager` (.part resume, SHA-256 verify, atomic promote) into a real `FileInstallEngine`; `LocalAiHubPanel` (new) mounted in Settings → On-device. 7 new tests.
5. **Security (Feature F)**: `CredentialVault` backed by the Android Keystore on Android (AES-256-GCM key in AndroidKeyStore; in-memory fallback off-Android; remove/clear for revoke flows); `LocalProviderRegistration` persists api keys only as `vault:` encrypted references (one-time verified migration of legacy plaintext JSON; legacy `id=secret` line files import through `CredentialVault.migrateLegacyFile`); `SecretRedaction` wired into the provider UI display paths. 4 new tests.

**Tests:** 65 Kotlin tests green in the batch-2 harness; `go build/vet/test ./...` green (20 test packages).

---

## Commit `ce77810` — Fix the two CI races: atomic task.json writes, single-worker download control

**Push:** 2026-12-25 | **CI:** [run 51736598189](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51736598189) — **success** (go 1m30s; android 27m56s: Unit tests BUILD SUCCESSFUL 10m12s, Debug APK 3m12s, Release APK 12m47s; attempt 1 hit a Kotlin-daemon OOM compile flake — infra, identical config compiled fine before and after)

**Fixed:**

1. **Go torn-read race** (`hubservice.go`): `writeTask` now writes `task.json` atomically (temp + rename). The API lists tasks while download goroutines update them; a torn read could make a just-started task vanish from a listing (CI: "StartDownload did not create a task"). The test polls briefly for the fresh task instead of one immediate listing read.
2. **Kotlin worker-overlap race** (`LocalAiHubController.kt`): the worker's `running` flag was set inside the thread, so a worker that had not been scheduled yet was invisible — a resume could spawn a second worker and both raced on the same staging file (NoSuchFileException on promote, or a canceled worker re-creating the staging dir its cancel had just deleted). `running` is now set synchronously in `startDownload`/`resume` and cleared in a top-level `finally`; `runDownloadTask` early-returns (without creating any staging dir) when the task was canceled/paused before the worker started; a worker crash lands the record in `CANCELED`/`PAUSED`/`FAILED` instead of leaving it stuck in `DOWNLOADING`. `isDownloadRunning(taskId)` exposes the live state.

**Tests:** `LocalAiHubControllerTest` 30 consecutive runs 0 failures (was 3/20); modelhubapi ×10 runs green; claude/buildtest ×3 runs green; full `go test ./...` green.

---

## Commit `3ae4693` — CI hardening: verify built APKs and upload them as artifacts

**Push:** 2026-12-26 (this batch) | **CI:** pending

**Changed (`.github/workflows/ci.yml` only):**

1. **Verify Debug APK**: `apksigner verify --verbose --print-certs`, `zipalign -c -v 4`, `sha256sum` — the APK path is discovered dynamically (`find app/build/outputs/apk/debug -name "*.apk"`) because the build renames outputs via `archivesName.set("antiGem$apkSuffix")`.
2. **Verify Release APK**: same three checks; the step title labels the signing as "CI-only throwaway keystore — NOT a distributable release signature".
3. **Artifact upload**: `actions/upload-artifact@v4` for `antigem-debug-apk` and `antigem-release-apk` (30-day retention).

---

## Documentation (this batch)

- `STATUS.md` (new): audit-blocker table + remaining gaps.
- `IMPLEMENTATION_MAP.md` (new): feature → files → status → commit.
- `IMPLEMENTATION_LOG.md` (this file): chronological evidence log.
- `TEST_REPORT.md` (new): test inventory and real results.
- `RELEASE_REPORT.md` (new): artifact identity, signing caveats, verification steps.
- `MODEL_COMPATIBILITY_MATRIX.md` (updated): provenance clarified; states unchanged (no live run).
- `CLAUDE_CODE_COMPATIBILITY_TEST_REPORT.md` (updated): proxy wiring recorded; live certification stays `not_run`.

---

## Cleanup (2026-12-26) — Remove the Local AI Hub / ModelHub scope

**Commits:** `cb7c480` (the removal; 97 files changed, +5/−8,527: 93 files
deleted, 4 edited), `337fb8a` (ci.yml `workflow_dispatch` fallback).
**CI:** after the repo owner re-enabled Actions, run
[51911600365](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51911600365)
(workflow_dispatch, HEAD `57cebb8`) completed **success** — go 1m24s; android
28m52s: Unit tests, Debug APK, Release APK, Verify Debug/Release (apksigner,
zipalign, sha256) and Upload Debug/Release all green. Artifacts:
`antigem-debug-apk` (17898851838) / `antigem-release-apk` (17899460006);
release signer CN=AntiGem CI (throwaway), see `RELEASE_REPORT.md`.

**Basis:** the two specs were re-read in full and the baseline
`antigem-2.0.9.zip` was re-extracted and diffed against `stage0-closure` to
build the removal matrix; every removal target was verified self-contained
(zero inbound references from kept code) before deletion.

**Removed (per the cleanup mandate):**

1. **Go**: `pkg/modelhubapi` (the `/api/modelhub/*` service: real sources,
   resumable downloads, persisted state) and `pkg/bridgeapi` (Feature G §G.12
   hub contract, zero importers); `main.go` lost only the modelhubapi import
   and registration block — the `/api/claudecode/*` proxy routes,
   `SetWorkspaceRoot` and `buildtest.RegisterMCP` wiring are untouched.
2. **Kotlin store/discovery**: 10 `data/modelhub` files (store, schema,
   records, repository, reconciler, connectors incl. `AndroidModelHubStore`,
   `ModelMetadata`, `SourceConnectorImpls`, `ArtifactCompatibilityManifest`).
3. **Hub UI**: all 12 `ui/homelayout/LocalAiHub*` files and the
   `LocalChatUi.kt` panel mount (the baseline screen is restored verbatim).
4. **Fit/licence/runtime-catalog**: `data/hostfit` (5), `data/licence` (1),
   `data/runtime` (4: `RuntimeCatalog`, `RuntimeSelection`,
   `RuntimeAdapterRegistry`, `PortAllocator`).
5. **Install/download engine used only by the hub**: `data/installer` (6),
   `ui/components/DownloadManager.kt`, `data/local/InstallerRecord.kt`, and the
   two `AntiGemApplication` attach lines (`LocalProviderRegistry.attach` for
   the provider hub is kept).
6. **Hub-scope security helpers with zero callers**: `ArtifactSafety.kt`,
   `RuntimeServerSecurity.kt` (the keep-list security — `CredentialVault`,
   `SecretRedaction`, `ConfirmationGates`, `SecurityAudit` — is untouched).
7. **G-H model-certification cluster**: 6 `data/agent` root files
   (`AgentCapabilityLevels`, `CertificationPipeline`,
   `CompatibilityStrategyRules`, `RequiredTestPrompts`,
   `AntiGemDeliverableCriteria`, `ClaudeCodeCompatibilityView`).
8. **Tests**: the 36 test files that exclusively covered the removed code.

**Slimmed (shared helpers, callers preserved):**

- `data/modelhub/ModelHubHttp.kt` reduced to the `HttpTransport` /
  `HttpExchange` / `HttpExchangeResult` abstractions that
  `HttpModelListDiscoverer` (kept, Feature A provider hub) injects;
  `UrlHttpTransport`, `UrlSafety` and `ApiCache` (connector-only) were removed.

**Kept (verified wired, per the mandate):** baseline features; Claude
Compatibility Proxy (`pkg/claudecode`, `pkg/claude/{compat,proxyenv}.go`,
`manager.go`, `providers.go`, `/api/claudecode/*`); Build & Test MCP
(`pkg/buildtest` + wiring); security keep-list; provider hub (Feature A:
`ProviderHub*`, `ProviderWizardFlow`, `HttpModelListDiscoverer`,
`LocalProviderRegistration`, `ClaudeProvidersPage`); `UnifiedMcpCatalog` +
`McpTransportSupport` (Feature C metadata); project memory (Feature E);
`GatewayManifest` (A.3); `AtomicFileWrite`; the terminal/env/netcap
infrastructure fixes.

**Verification (local, real):** `go build ./...` exit 0; `go vet ./...` clean;
`go test ./...` — 18 test packages all `ok`, zero failures (delta from the
pre-cleanup 20 = exactly the two deleted packages); `netcap` suite green;
764-import Kotlin resolution check passed; removed-symbol sweep clean.
**CI verification of the post-cleanup tree: run 51911600365 — success**
(full pipeline incl. Kotlin unit tests, both APKs, apksigner/zipalign/sha256
verification and artifact upload; evidence in `TEST_REPORT.md` and
`RELEASE_REPORT.md`).
