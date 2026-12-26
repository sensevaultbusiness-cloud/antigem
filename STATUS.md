# AntiGem 2.0.9 — Stage 0 Closure Status

**Branch:** `stage0-closure` | **Base:** upstream v2.0.9 tag
**Head:** Local AI Hub / ModelHub scope removed (cleanup), Claude compat proxy + Build & Test MCP + security kept

## Scope change (2026-12-26 cleanup)

The Local AI Hub / Local Model Hub scope (Feature G hub + Feature G-H model
certification) has been **removed from the codebase** in the cleanup commit
(97 files changed: 93 deleted, 4 slimmed/edited; −8,527 lines, +5). Removed:
the Kotlin hub store/discovery/connectors (`data/modelhub` store layer,
`AndroidModelHubStore`), the 12 `ui/homelayout/LocalAiHub*` screens and their
`LocalChatUi` mount, the `data/installer` engine, `ui/components/DownloadManager`,
`data/hostfit`, `data/licence`, `data/runtime` (runtime catalog), the hub-scope
`ArtifactSafety`/`RuntimeServerSecurity` helpers, the G-H certification cluster
(`data/agent` root), the Go `pkg/modelhubapi` (`/api/modelhub/*`) service and the
`pkg/bridgeapi` hub contract, plus the 36 test files that exclusively covered them.

Kept, per the cleanup mandate: all baseline features, the Claude Compatibility
Proxy (`pkg/claudecode`, `pkg/claude/manager.go`, `/api/claudecode/*`, per-session
token/env), the Build & Test MCP (`pkg/buildtest`, `/api/mcp/build-test`, workspace
confinement, redaction), security (`CredentialVault`/Keystore, `SecretRedaction`,
`ConfirmationGates`, `SecurityAudit`), the provider hub (Feature A:
`ProviderHub*`, `ProviderWizardFlow`, `HttpModelListDiscoverer`,
`LocalProviderRegistration` with `vault:` keys, `ClaudeProvidersPage`), project
memory, `AtomicFileWrite`, `GatewayManifest`, the MCP catalog helpers
(`UnifiedMcpCatalog`, `McpTransportSupport`) and the slimmed shared
`ModelHubHttp.kt` (only `HttpTransport`/`HttpExchange`/`HttpExchangeResult`,
consumed by `HttpModelListDiscoverer`).

## Audit Blockers

| # | Blocker | Status |
|---|---|---|
| 1 | Static ~7-model fixture catalog; fake sizes/hashes/dates | **SCOPE REMOVED** (2026-12-26 cleanup): the Local Model Hub discovery/catalog code was deleted from the codebase. Historical note: Batch 1 (`c4e3a5b`) had made all six connectors query real official APIs over an injectable `HttpTransport`. |
| 2 | `/api/modelhub/*` served by a no-op memory stub | **SCOPE REMOVED** (2026-12-26 cleanup): the entire `pkg/modelhubapi` service and its `/api/modelhub/*` registration were deleted. Historical note: Batch 1 (`c4e3a5b`) had wired `NewRealService`. |
| 3 | Claude Compatibility Proxy unwired | **RESOLVED** (Batch 2, `19c1f0d`) — **unaffected by the cleanup**: `pkg/claudecode/{proxy,translate,sse,session}` wired into `pkg/claude` — chats on `openai_dialect` providers get a per-session loopback Anthropic↔OpenAI translation proxy with an ephemeral token (Bearer/x-api-key, constant-time); the provider's real key never reaches the CLI or settings files; SSE flushed live per event; bridge mux serves token-addressed `/api/claudecode/*` routes; proxies stop with the session. |
| 4 | No real downloading in Feature G | **SCOPE REMOVED** (2026-12-26 cleanup): the hub download/install path (Go + Kotlin) was deleted with the hub. Historical note: Batch 1/2 had made both halves real (Range resume, SHA-256 verify, atomic promote). |
| 5 | Zero live Claude Code certification | **OPEN** — `not_run`. The G-H certification pipeline code was removed with the hub; what remains is the proxy layer (contract-tested: translation, auth, SSE, per-session isolation). A live certification requires an installed model runtime + live Claude Code CLI host; none is available in the CI sandbox. |
| 6 | **GitHub Actions disabled on the repository** | **RESOLVED** — the repo owner re-enabled Actions (2026-12-26). The full pipeline then ran on the post-cleanup HEAD `57cebb8` via `gh workflow run CI --ref stage0-closure` (the `workflow_dispatch` trigger added in `337fb8a`): run [51911600365](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51911600365) — **success** (go 1m24s; android 28m52s: Unit tests, Debug APK, Release APK, Verify Debug/Release, Upload Debug/Release all green). |

## Verification state after the cleanup

- **Go (locally, this device):** `go build ./...` exit 0; `go vet ./...` clean;
  `go test ./...` in `agy_ide_bridge` — **18 test packages, all `ok`, zero
  failures** (20 before the cleanup; the only delta is the two removed packages
  `pkg/modelhubapi` + `pkg/bridgeapi`); `netcap` suite all green. Exact commands
  and output in `TEST_REPORT.md`.
- **Kotlin consistency (locally):** full-tree import-resolution check over all
  764 distinct `ai.antigem.*` imports (every import resolves to a surviving
  declaration) and a symbol sweep proving zero remaining references to any
  removed class/file.
- **CI (authoritative, post-cleanup):** [run 51911600365](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51911600365)
  on HEAD `57cebb8` — **success**. go job: bridge + netcap `go test ./...` green
  (1m24s). android job (28m52s): Unit tests ✅ (`:app:testDebugUnitTest`) ·
  Debug APK ✅ · Release APK ✅ · Verify Debug APK ✅ (apksigner + zipalign +
  sha256) · Verify Release APK ✅ · Upload Debug APK ✅ · Upload Release APK ✅.
  Artifacts: `antigem-debug-apk` (17898851838) and `antigem-release-apk`
  (17899460006) — checksums and signing details in `RELEASE_REPORT.md`.

## Remaining honest gaps (non-blocking)

- The compat proxy's OpenAI backend is non-streaming: the full answer arrives, then the proxy synthesizes the Anthropic SSE sequence. Token-by-token upstream streaming is a future slice.
- `openai_dialect` is accepted by the bridge provider JSON but the app's provider editor has no toggle for it yet.
- The Release APK produced by CI is signed with a **CI-only throwaway keystore** (`CN=AntiGem CI`, storepass `ci-only`). It is **not a distributable release signature** — shipping a real release requires the project owner's own keystore via the `ANTIGEM_KEYSTORE*` env vars (no keystore is ever committed).
- CI APK verification steps (`apksigner`, `zipalign`, `sha256sum`, `upload-artifact`) are wired in `.github/workflows/ci.yml` (commit `3ae4693`/`1cb9521`) and proven by run `51853537922`; they await a new run for the post-cleanup tree (Blocker 6).

## CI verification (Phase F/G hardening — commit `3ae4693`)

- `apksigner verify --verbose --print-certs` on both the Debug and Release APKs
- `zipalign -c -v 4` on both
- `sha256sum` printed to the job log
- `actions/upload-artifact@v4` for `antigem-debug-apk` and `antigem-release-apk` (30-day retention)
