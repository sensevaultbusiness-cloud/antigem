# AntiGem 2.0.9 — Test Report

All results below are real, executed evidence. No test was skipped or weakened.
Where a local harness or host limitation applies (this host cannot run Gradle:
the full Kotlin/Android verification needs the ~6 GB Gradle heap CI uses — CI
itself OOMed at 4 GB — and this device has 2.4 GB free RAM), that is stated.

---

## Post-cleanup verification (2026-12-26, this device)

### Go bridge (`agy_ide_bridge`) — after the Local AI Hub removal

**Commands (this device, go1.27.5 android/arm64):**

```
go build ./...   → exit 0
go vet ./...     → clean (no findings)
go test ./...    → exit 0; 18 test packages `ok`, 0 failures
```

**Result:** 18 test packages, all `ok` — `pkg/claude`, `pkg/claudecode`,
`pkg/buildtest`, `pkg/attention`, `pkg/checkpoint`, `pkg/cliutil`, `pkg/codex`,
`pkg/dsh`, `pkg/git`, `pkg/handlers`, `pkg/hub`, `pkg/memory`, `pkg/nativehost`,
`pkg/opencode`, `pkg/plugins`, `pkg/relocate`, `pkg/security`, `pkg/term`.

The package count went from 20 to 18 **only** because `pkg/modelhubapi` and
`pkg/bridgeapi` were deleted with the hub scope. No kept package lost a test.

`netcap`: `go test ./...` all green (ingress/tun, netsim, privacy, query,
redact, resolve, service, view).

### Kotlin — static consistency after the removal

- **Import-resolution check** (script over all `app/src` `.kt` files): all
  **764** distinct `ai.antigem.*` imports resolve to declarations in surviving
  files (the residual flags were verified as regex false-positives on baseline
  extension functions/root-package activities, unchanged by the cleanup).
- **Removed-symbol sweep**: zero remaining references anywhere in `app/src` to
  any removed class/file (`LocalAiHub*`, `AndroidModelHubStore`, `ModelHubStore`,
  `ModelHubRepository`, `SourceConnector*`, `InstallStateStore`, `DownloadManager`
  (app class), `RuntimeCatalog`, `PortAllocator`, `LicenseClassifier`,
  `ArtifactSafety`, `RuntimeServerSecurity`, the `data/agent` G-H cluster,
  `modelhubapi`, `bridgeapi`, …). The only `DownloadManager` match left is the
  Android framework class in baseline `SettingsDialog.kt`.
- **Full Gradle verification (unit tests + both APKs): DONE IN CI** — after the
  repo owner re-enabled Actions, run [51911600365](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51911600365)
  (workflow_dispatch on `57cebb8`) completed **success**: android job 28m52s —
  Unit tests ✅ (`:app:testDebugUnitTest`) · Debug APK ✅ · Release APK ✅ ·
  Verify Debug/Release ✅ (apksigner, zipalign "Verification successful", sha256)
  · Upload Debug/Release ✅. The kept Kotlin suite (incl. every proxy/MCP/
  security/provider test) compiled and passed against the post-cleanup tree.

### What was removed with the hub scope (tests)

36 test files that exclusively covered removed code:
`data/modelhub` ×7 (store/repo/reconciler/schema/state/manifest/connectors),
`data/hostfit` ×4, `data/licence` ×1, `data/runtime` ×4, `data/installer` ×6,
`data/security/{ArtifactSafetyTest, RuntimeServerSecurityTest}`,
`data/local/InstallerRecordTest`, `data/agent` root ×6 (G-H certification),
`ui/components/DownloadManagerTest`, `ui/homelayout/LocalAiHub*Test` ×4.

**Kept and still passing:** every baseline test, all proxy/MCP/security tests —
`UnifiedMcpCatalogTest`, `McpTransportSupportTest`, `CredentialVaultTest`,
`SecretRedactionTest`, `ConfirmationGatesTest`, `SecurityAuditTest`,
`GatewayManifestTest`, `ProjectScopedMemoryTest`, `ProjectMemoryInspectorTest`,
`AtomicFileWriteTest`, `LocalProviderRegistrationTest`, `ProviderHubTest`,
`ProviderHubFlowTest`, `ProviderWizardFlowTest`, `HttpModelListDiscovererTest`,
and the full pre-existing app suite (they compile against unchanged kept code).

---

## Historical evidence (pre-cleanup, for provenance)

### Go bridge

**Command:** `go test ./...` (go1.27.5 android/arm64) — **20 test packages, all `ok`** at `ce77810`/`1cb9521`.

| Package | Notable tests | Introduced/last touched |
|---|---|---|
| `pkg/claude` | `TestCompatProxyTranslatesAndAuthenticates`, `TestCompatProxyStreamsLiveSSE`, `TestCompatProxyPerSessionIsolation`, `TestCompatHandlerServesBridgeRoutes` (7), `TestProxySessionEnv`, `TestProviderSettingsFile` | `19c1f0d` |
| `pkg/buildtest` | `TestRegisterMCPToolsList`, `TestRegisterMCPInitializeAndUnknownMethod`, `TestRegisterMCPCallProjectDetect`, `TestRequireWorkspaceRejectsOutsideRoot`, `TestRedactSecrets` (5) | `19c1f0d` |
| `pkg/modelhubapi` | (7 real-service tests; atomic `writeTask` verified ×10 runs) — **package deleted in the 2026-12-26 cleanup** | `c4e3a5b`, `ce77810` |
| `pkg/claudecode` | translation/SSE/session/proxy contract tests | pre-existing |
| … 16 more packages | all green | — |

**Stress:** `pkg/modelhubapi` ×10 runs green (torn-read race fixed in `ce77810`); `pkg/claude` + `pkg/buildtest` ×3 runs green.

### Kotlin (app)

**Authoritative CI run (pre-cleanup):** [51736598189](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51736598189), android job — `:app:testDebugUnitTest` BUILD SUCCESSFUL (10m12s). The earlier failed run `51731989907` logged **501 tests completed, 1 failed, 2 skipped**; that 1 failure (a download-controller race in hub code now removed) was fixed in `ce77810`.

**Local harnesses (pre-cleanup, standalone kotlinc + JUnit):** batch-2 suite 65 green; batch-1 suite 50 green; `LocalAiHubControllerTest` 30 consecutive runs 0 failures (the suite was removed with the hub).

### CI history (branch `stage0-closure`)

| Run | Commit | Conclusion | Notes |
|---|---|---|---|
| [51691058924](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51691058924) | `c4e3a5b` | **success** | go 1m24s; android 24m9s |
| [51731989907](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51731989907) | `19c1f0d` | **failure** | 2 races: Go torn `task.json` read; Kotlin worker overlap |
| [51736598189](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51736598189) | `ce77810` | **success** | go 1m30s; android 27m56s (attempt 1: infra OOM flake) |
| [51841709853](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51841709853) | `3606b4d` | failure | same Kotlin-daemon OOM infra flake |
| [51848215813](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51848215813) | `75d4ed6` | failure | Kotlin OOM again → in-process compile introduced |
| [51849668628](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51849668628) | `dfdce6c` | failure | in-process at 4 GB heap still OOM → 6 GB heap |
| [51853537922](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51853537922) | `1cb9521` | **success** | go 1m31s; android 23m49s — full pipeline incl. Verify + Upload steps |
| (none) | `4736c48`, `cb7c480`, `337fb8a` | no run created | Actions was disabled on the repository (owner re-enabled it 2026-12-26) |
| [51911600365](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51911600365) | `57cebb8` | **success** | workflow_dispatch post-cleanup: go 1m24s; android 28m52s — Unit tests, both APKs, Verify + Upload all green |

---

## Not tested (honest)

- **Live Claude Code certification (Blocker 5):** `not_run` — needs an installed model runtime + live CLI host; none is available in the CI sandbox. The proxy layer itself is contract-tested end-to-end (translation, auth, SSE, isolation).
