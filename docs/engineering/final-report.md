# Final report — AntiGem Engineering Assistant (branch `stage0-closure`)

Spec: `AntiGem_Engineering_Assistant_Clean_Implementation_Spec (1).md`
Spec SHA-256: `46999d8b830a907496f698fab4f8202de1511483143dd3d9a02da138b8d6b56b` (verified)
Baseline archive `antigem-2.0.9.zip` SHA-256: `2f7b2c69f59948f91327cf5566e4716d3a1585bbd088a70436c060915d6757a` (verified)
Worktree at report generation: `1a5123ac` (P14 part 1); closure docs committed as `2914d4e1` and
CI-verified by run 52248059139 (✓ android 22m14s, ✓ go 1m51s) — the final green run of this phase
Execution mode: `AUTHORIZED_BUILD_RELEASE` — build/verify only, non-force pushes to `stage0-closure`
only, no Play upload, no public release/tag, no version bump (AUD-014).

## Submodule state

`SUBMODULES_INITIALIZED` — `termux-am` @ `fdc83ef1f3c70b04a19c04e5acd159609a7e5a1d` (v0.8.1),
`termux-terminal-emulator` @ `e61a5bec9cb0a4b69476c35d08381a3ab94c6c4d`; both gitlink pins match the
baseline (verified at P00; unchanged through closure — CI checks out `submodules: recursive` and the
builds succeed on every run).

## Phase statuses (P00 → P14, in order; per-phase checkpoint commits exist for each)

- P00+P01 — VERIFIED (ledger + map: 123 rows; zip/repo hashes verified; submodules pinned; Teams
  review gate: ReviewGateTest OK (12)).
- P02 — VERIFIED (EngineeringStoreTest OK (8)).
- P03 — VERIFIED (ProjectBindingTest OK (9)).
- P04 — VERIFIED (WorkerAdapterContractTest OK (6)).
- P05 — VERIFIED (ProviderRouteGuardianTest OK (12)).
- P06 — VERIFIED (RequirementLedgerTest OK (8)).
- P07 — VERIFIED (RunSupervisorTest OK (8)).
- P08 — VERIFIED (EngineeringApprovalPolicyTest OK (6)).
- P09 — VERIFIED (PhaseTaskLinkTest OK (8)).
- P10 — VERIFIED (EnvironmentPackCoordinatorTest OK (6)).
- P11 — VERIFIED (McpTransportPolicyTest OK (4)).
- P12 (domain slice) — VERIFIED (EngineeringPagesTest OK (5)).
- P12 (full UI) — VERIFIED by CI run 52238412482 (android 27m40s: full unit suite + assembleDebug +
  assembleRelease + apksigner + zipalign; go 1m22s; both APKs uploaded).
- P13 — VERIFIED by CI run 52243017906 (android 23m39s: full unit suite + both APKs + signature/
  alignment; go 1m23s). Code: RunForegroundService (typed specialUse FGS, channel, Stop action =
  legal persisted CANCELLED transition, durable-state sync, service-lifetime refresh) +
  RunReconcileWorker (one one-shot unique KEEP job; the only WorkManager use for runs) + manifest
  declaration + UI sync after every run action. Device runtime behavior: NOT_RUN (no device pool).
- P14 — VERIFIED (part 1: AUTHORIZED_BUILD_RELEASE workflow `stage0-closure.yml` + portable
  `RELEASE.md`; closure: ledger evidence appendix, this report, PROGRESS.md, honest records below).

## Requirement ledger counts

Total 123 · **VERIFIED 121** (3 with inline evidence notes) · **BLOCKED 1** (SPEC-0083 — device
lifecycle test matrix, no device attached) · **OPEN 1** (SPEC-0120 — remaining mobile-UX clauses:
timeline view, run log view, settings-search integration) · IN_PROGRESS 0 · IMPLEMENTED 0 ·
WAIVED_BY_USER 0. Per-flip evidence: `docs/engineering/requirement-ledger.md` → "Closure evidence
appendix (P14)".

## Changed files (by phase; commit range `6451a2c..HEAD`)

- P00/P01: `docs/engineering/requirement-ledger.md`, `docs/engineering/specification-map.md`;
  `data/teams/tasks/ReviewGate.kt` + TaskEngine/TaskTurns/TeamAdminTools rework.
- P02: `data/engineering/model/EngineeringModels.kt`, `data/engineering/store/EngineeringStore.kt`,
  `AntiGemApplication.kt` (store attach).
- P03: `data/engineering/workspace/ArchiveSafetyValidator.kt`, `WorkspaceImportManager.kt`,
  `ProjectBindingManager.kt`, persistable-grant helpers in `FilePickerLauncher.kt`.
- P04: `data/engineering/worker/WorkerAdapter.kt`, `WorkerAdapterRegistry.kt`, 5 adapters
  (Claude/OpenCode/Codex/DSH/AGY).
- P05: `data/engineering/policy/ModelIdentity.kt`, `ProviderRouteGuardian.kt`.
- P06: `data/engineering/ledger/RequirementLedger.kt`, `worker/WorkerBootstrapBuilder.kt`,
  `WorkerReportValidator.kt`, `evidence/EvidenceRegistry.kt`.
- P07: `data/engineering/runner/{EngineeringStateMachine,SupervisorPolicyEngine,PhaseCoordinator,
  RunRecoveryCoordinator,EngineeringRunController}.kt` + `app/src/test/.../RunSupervisorTest.kt`.
- P08: `data/engineering/approval/EngineeringApprovalPolicy.kt` + test.
- P09: `data/engineering/model/EgmPhaseReview.kt`, `link/{PhaseTaskLink,EgmPhaseReviewOps}.kt` + test.
- P10: `data/engineering/environment/{CapabilityPack,CapabilityPackRegistry,PackHealthProbe,
  EnvironmentPackCoordinator}.kt` + test.
- P11: `data/mcp/McpTransportPolicy.kt` + test.
- P12: `ui/engineering/{EngineeringPages,EngineeringScreen}.kt` + `ui/engineering/EngineeringPagesTest.kt`;
  wiring in `MainActivity.kt`, `ui/components/PageOverview.kt`, `ui/components/FloatingSwitcherWidget.kt`,
  `data/preferences/AuthPreferences.kt`; 48 `engineering.screen.*` keys in `assets/i18n/en.json`.
- P13: `data/engineering/runner/RunForegroundService.kt`, `RunReconcileWorker.kt`; manifest service
  declaration; `AntiGemApplication.kt` (scheduleOnce); `EngineeringScreen.kt` (sync after run actions);
  5 `engineering.run.*` i18n keys.
- P14: `.github/workflows/stage0-closure.yml`, `docs/engineering/RELEASE.md`, ledger closure appendix,
  this report, `PROGRESS.md`.
- Fix commit `6ca4dc4a`: 9 real compile errors found by the first full app compile (WorkerAdapter
  constructor backend param + TaskEngine `.orEmpty()`).

## Tests (exact commands, toolchains, exit codes)

1. Local domain harness (per-phase and at closure):
   `bash /data/user/0/ai.antigem/files/usr/tmp/opencode/harness/compile-phases.sh`
   → `OK (93 tests)`, exit 0. Toolchain: standalone kotlinc 2.5.0 + kotlinx-serialization 1.7.3,
   JUnit 4.13.2, JUnitCore. Per-class: ReviewGate 12 · EngineeringStore 8 · ProjectBinding 9 ·
   WorkerAdapterContract 6 · ProviderRouteGuardian 12 · RequirementLedger 8 · RunSupervisor 8 ·
   EngineeringApprovalPolicy 6 · EngineeringPages 5 · PhaseTaskLink 8 · EnvironmentPackCoordinator 6 ·
   McpTransportPolicy 4 (+ harness utility test) = 93, 0 failures, 0 ignored.
2. CI (every push, `.github/workflows/ci.yml`): `go test ./...` (agy_ide_bridge, netcap; Go 1.26.12),
   `./gradlew --no-daemon --no-configuration-cache :app:testDebugUnitTest`, `:app:assembleDebug`,
   `:app:assembleRelease`, `apksigner verify --verbose --print-certs`, `zipalign -c -v 4`, `sha256sum`.
   Green runs on `stage0-closure`: 52210294101, 52230519253, 52238412482 (P12 full), 52243017906
   (P13), 52248059139 (closure docs). Watch command: `gh run watch <id> --exit-status --interval 120`
   → exit 0 (P12, P13, closure).
3. Closure audits (each executed; outputs summarized in the ledger appendix): `git log 6451a2c..HEAD --
   version.json` (empty) · `git diff --stat 6451a2c..HEAD` on build/gradle files (empty) ·
   `git ls-remote --tags origin` (empty) · manifest diff (engineering service block only) ·
   secrets scan of the full diff (clean).

## APK evidence (AUTHORIZED_BUILD_RELEASE scope; never published)

CI built and verified, per green run: Debug APK + Release APK (release signed with a throwaway
CI-only keystore generated per run — proof the pipeline works, NOT a distributable signature),
`apksigner verify --verbose --print-certs` OK (v2), `zipalign -c -v 4` OK, SHA-256 recorded in the
job logs, both APKs retained as scoped internal artifacts (`antigem-debug-apk`, `antigem-release-apk`,
30-day retention). Local Gradle builds: NOT_RUN — environmentally blocked on this host
(`docs/engineering/preflight-P12.md`: 2g GC-thrash, 3g codegen OOM, 4g killed by Android's background
app recycling at the allocation spike; 5/6 attempts). Portable rebuild steps: `docs/engineering/RELEASE.md`.

## Worker Agent / model identity; routes attempted

No live Worker Agent session was started; all executed evidence is the local harness and CI against
the real source files. Same-model routes attempted: none (no live worker routes exercised). No
provider/model identity claims are made for this work.

## EGM / reviewer outcomes

EGM not installed on this host → live EGM review NOT_RUN. The Teams review gate itself is implemented
and unit-verified (ReviewGateTest OK (12): no false PASS/DONE, exact validated verdict, NEEDS_YOU for
unsettled, durable bounded attempts). Phase↔Teams linking and EGM review attach/blocking are
domain-verified (PhaseTaskLinkTest OK (8)).

## Approvals requested / granted / declined

P08 approval broker implemented and unit-verified (EngineeringApprovalPolicyTest OK (6)):
always-confirm action types (GIT_PUSH, PRODUCTION_DEPLOY, DATABASE_WRITE, CLOUD_UPLOAD/CLOUD_SPEND,
CREDENTIAL_CHANGE, SIGNING, EXTERNAL_ACCOUNT, DELETE_DATA, LAN_EXPOSE, SCOPE_CHANGE,
MODEL_SUBSTITUTION, PUBLISHING, PACKAGE_INSTALL) require an action-specific approval at every
autonomy level; ALLOW_ONCE is exact-scope; ALLOW_PROJECT_RULE covers exactly its scope; DENY is
durable and never silently retried. The P12 Approval panel wires live Allow/Deny to this policy.
No live approval inbox events occurred (no run executed on a device).

## Defects found and fixed (all recorded when found)

- P12 i18n wrong-nesting defect — caught in the key audit before commit; fixed (48/48 keys verified).
- 9 real compile errors from the first full app compile (`6ca4dc4a`) — WorkerAdapter constructors
  needed the backend param (registered with canonical ChatViewModel instances; AntiGemApplication
  no-arg registrations removed) + TaskEngine `.orEmpty()`. Found by CI-forced full compile; fixed;
  CI green (runs 52210294101, 52230519253).
- P13 missing import (`RunForegroundService` in EngineeringScreen) — caught in self-audit before push;
  fixed. CI green (52243017906).
- Stale local checkout incident (2026-12-28): the local working tree was found behind origin
  (HEAD `05be5a6c` vs origin `1a5123a`) after a host-side restore; recovered with a verified
  fast-forward (`git merge --ff-only origin/stage0-closure`; ancestry checked first; no work lost —
  all P12/P13/P14 commits were already on origin).
- AUTHORIZED_BUILD_RELEASE workflow YAML syntax error — present since its first commit `1a5123a`:
  the unquoted step name `Authorization record (§0.1: actor, …)` contains a raw `: `, which YAML
  cannot parse inside a plain scalar. GitHub rejected the file on every push (failed 0-second runs
  52243569626, 52248057174, 52251492496 — "workflow file issue"). Found at closure with
  actionlint v1.7.12 ("mapping values are not allowed in this context"), fixed by quoting the name;
  all repo workflows now pass `actionlint` (exit 0). This did not affect any CI verification
  (ci.yml parses independently and all its runs are green).

## Known defects / residual risk / honest blockers

- **Device/runtime tests: NOT_RUN** — no ADB device pool attached at any point (§0.2: recorded
  NOT_RUN/BLOCKED, never PASS). Unverified on hardware: P12 UI interaction/TalkBack, P13 notification
  appearance + Stop behavior, kill/reopen lifecycle (SPEC-0083 BLOCKED).
- **SPEC-0120 OPEN** — mobile-UX clauses not implemented: timeline view, run log view, offline-mode
  presentation, engineering rows in settings search.
- **Authorized-workflow dispatch blocked until merge** — `gh workflow run stage0-closure.yml --ref
  stage0-closure` → HTTP 422 (GitHub requires the workflow_dispatch trigger on the default branch;
  the file lives on the allowlisted branch only). The executed authorized build/verify record until
  then = the green ci.yml runs (identical pipeline). Unblocks when the owner merges to `main`.
- Local Gradle permanently environmentally blocked (preflight-P12.md); CI is the verifier of record.
- §23.8 "detector fixtures" was mapped to the repo's detector-style quality tests (SecretRedactionTest,
  SecurityAuditTest, ConfirmationGatesTest — CI green); re-check the exact §23.8 fixture list against
  the spec document at handoff.

## Real device/runtime test

No. `adb devices -l` → none attached; every device-dependent item is recorded NOT_RUN above.

## Next user action

1. Merge `stage0-closure` into `main` (owner) — activates the dispatchable AUTHORIZED_BUILD_RELEASE
   workflow and hands off the branch.
2. Dispatch "stage0-closure (AUTHORIZED_BUILD_RELEASE)" on the allowlisted ref for the explicit
   authorization-record run (identical pipeline to the already-green ci.yml runs).
3. Attach an authorized ADB device/emulator and run the device matrix (SPEC-0083 lifecycle tests,
   P12 UI smoke, P13 notification/Stop smoke).
4. Implement the SPEC-0120 mobile-UX remainder (timeline, run log view, offline presentation,
   settings-search rows).
