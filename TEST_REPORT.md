# AntiGem 2.0.9 — Test Report

All results below are real, executed evidence. No test was skipped or weakened.
Where a local harness was used (the host cannot run Gradle: no jlink in its JDK),
that is stated; CI is the authoritative check for the full app.

---

## Go bridge (`agy_ide_bridge`)

**Command:** `go test ./...` (go1.27.5 android/arm64)
**Result:** 20 test packages, all `ok`. No failures.

| Package | Notable tests | Introduced/last touched |
|---|---|---|
| `pkg/claude` | `TestCompatProxyTranslatesAndAuthenticates`, `TestCompatProxyStreamsLiveSSE`, `TestCompatProxyPerSessionIsolation`, `TestCompatHandlerServesBridgeRoutes` (7 new), `TestProxySessionEnv`, `TestProviderSettingsFile` | `19c1f0d` |
| `pkg/buildtest` | `TestRegisterMCPToolsList`, `TestRegisterMCPInitializeAndUnknownMethod`, `TestRegisterMCPCallProjectDetect`, `TestRequireWorkspaceRejectsOutsideRoot`, `TestRedactSecrets` (5 new) | `19c1f0d` |
| `pkg/modelhubapi` | `TestRealServiceSearchHFAndModelScope`, `TestRealServiceDownloadResumeVerifyPromote`, `TestRealServiceSourcesPersist`, `TestRealServiceHonestFailures` (7 new); `writeTask` atomicity fix verified by ×10 consecutive runs | `c4e3a5b`, `ce77810` |
| `pkg/claudecode` | translation/SSE/session/proxy contract tests | pre-existing |
| … 16 more packages | all green | — |

**Stress:** `pkg/modelhubapi` ×10 runs green (torn-read race fixed in `ce77810`); `pkg/claude` + `pkg/buildtest` ×3 runs green.

---

## Kotlin (app)

**Authoritative CI run:** [51736598189](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51736598189), android job — `:app:testDebugUnitTest` BUILD SUCCESSFUL (10m12s). The earlier failed run `51731989907` logged **501 tests completed, 1 failed, 2 skipped**; that 1 failure (a download-controller race) was fixed in `ce77810` and the suite passed on the rerun.

**Local harness** (standalone kotlinc + kotlinx-serialization plugin + JUnit 4.13.2 — used because Gradle cannot run on this host):

| Suite | Tests | Result |
|---|---|---|
| Batch-2 harness (controllers, catalog, vault, redaction, registry vault, DownloadManager, InstallStateStore, homelayout models) | 65 | **all green** |
| Batch-1 harness (SourceConnectorImpls, ProviderWizardFlow, ProviderHubFlow, LocalProviderRegistration, HttpModelListDiscoverer, InstallStateStore, DownloadManager) | 50 | **all green** (re-run after the Batch-2 registry change) |
| `LocalAiHubControllerTest` stress | 30 consecutive runs | **0 failures** (was 3/20 before the `ce77810` fix) |

Notable new Kotlin tests:

- `LocalAiHubControllerTest` (7): tab lists from the persisted store; download completes → verifies → installs (real transport, real engine, installation record with `storagePath`); pause/resume; cancel removes only that task's staging; verify reports integrity failure.
- `RuntimeCatalogTest` (4): the selection and adapter lists are projections of the catalog; fields agree; the Ollama GGUF/Ollama-package asymmetry is preserved.
- `CredentialVaultTest` additions via `LocalProviderRegistrationTest` (4): persisted file holds no plaintext key; round-trip through the vault; legacy plaintext JSON migrates one-time; legacy `id=secret` line file imports through `migrateLegacyFile`.

---

## CI history (branch `stage0-closure`)

| Run | Commit | Conclusion | Notes |
|---|---|---|---|
| [51691058924](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51691058924) | `c4e3a5b` | **success** | go 1m24s; android 24m9s |
| [51731989907](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51731989907) | `19c1f0d` | **failure** | 2 races: Go torn `task.json` read; Kotlin worker overlap |
| [51736598189](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51736598189) | `ce77810` | **success** | go 1m30s; android 27m56s (attempt 1: Kotlin-daemon OOM — infra flake, not a code failure; attempt 2 green) |

---

## Live smoke (Batch 1, before push)

Executed against the real official APIs from the host: HF search pagination (page-2 cursor returns different results), real tree with LFS sha256 (`unsloth/Llama-3.2-1B-Instruct-GGUF` BF16 GGUF: 2479595264 B, sha256 `f5d05e90d179…`), ModelScope OpenAPI search, Unsloth (author=unsloth filter). All honest — Ollama has no public search API and its connector says so.

---

## Not tested (honest)

- **Live Claude Code certification (Blocker 5):** `not_run` — needs an installed model runtime + live CLI host; none is available in the CI sandbox. The proxy layer itself is contract-tested end-to-end (translation, auth, SSE, isolation).
- **On-device SQLite behaviour of `AndroidModelHubStore`:** the schema and query fix are unit-tested; the store itself has never been opened on a device in these batches (it was never wired into the UI before `19c1f0d`).
- **Kotlin/Go hub sync through the bridge API:** two separate persistence stacks; no test covers a round-trip between them (documented remaining gap).
