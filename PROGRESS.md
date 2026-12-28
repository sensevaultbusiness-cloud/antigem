# Progress — AntiGem Engineering Assistant (branch `stage0-closure`)

## Completed

- P00+P01: spec preflight (hash verified), baseline zip hash verified, submodules at exact pins, requirement
  ledger + specification map (`docs/engineering/requirement-ledger.md`, 123 SPEC-xxxx entries,
  `docs/engineering/specification-map.md`); Teams review gate fixed (no false PASS/DONE).
- P02: engineering domain models + durable store (EngineeringModels/EngineeringStore, versioned JSON,
  quarantine; 8 tests).
- P03: project binding + SAF workspace importer (ArchiveSafetyValidator, WorkspaceImportManager,
  ProjectBindingManager; 9 tests).
- P04: WorkerAdapter facade + version probes (interface, registry, 5 adapters; 6 tests).
- P05: strict Model Policy + Provider Route Guardian (ModelIdentity, ProviderRouteGuardian; 12 tests).
- P06: requirement ledger + worker bootstrap/report contract (RequirementLedger, WorkerBootstrapBuilder,
  WorkerReportValidator, EvidenceRegistry; 8 tests).
- P07: run supervisor state machine + one-trigger controller (EngineeringStateMachine,
  SupervisorPolicyEngine, PhaseCoordinator, RunRecoveryCoordinator, EngineeringRunController; 8 tests).
- P08: approval broker policy with structural prompt-injection immunity (EngineeringApprovalPolicy +
  inbox records; 6 tests).
- P09: phase-Teams task linking, EGM review attach-to-phase, review-failure blocking, dependency gating
  (PhaseTaskLink, EgmPhaseReview, EgmPhaseReviewOps; 8 tests).
- P10: capability pack registry, environment pack coordinator, declared PackHealthProbe (4 files; 6 tests).
- P11: MCP transport/version interop policy (McpTransportPolicy; 4 tests).
- P12 (full): Engineering UI — ui/engineering/EngineeringScreen.kt (dashboard with the real one-trigger
  via EngineeringRunController: Start/Resume/Continue/Pause/Stop; ProjectBinding, RequirementLedger,
  WorkerStatus (probeAll), ModelPolicy, EnvironmentCenter, EvidenceViewer, Approval panels with live
  Allow/Deny wired to the P08 policy); MainActivity (AppViewMode.ENGINEERING + requested-mode route +
  content Box + onNavigateToEngineering + switcher map), PageOverview (tile + project-title status),
  FloatingSwitcherWidget (param + selection/icon/contentDesc), AuthPreferences (legacy lists gain
  engineering), en.json (48 engineering.screen.* keys; wrong-nesting defect found and fixed in audit).
  VERIFIED by CI run 52238412482 (android 27m40s: tests + assembleDebug + assembleRelease + apksigner
  + zipalign, both APKs uploaded; go 1m22s).
- P12 (domain slice): navigation registry contract (EngineeringPages.kt: stable page ids —
  legacy ids + Engineering ids, unique across surfaces; saved-switcher id validation) +
  EngineeringPagesTest (5 tests).
- P13: engineering run foreground service + bounded recovery — data/engineering/runner/
  RunForegroundService.kt (typed specialUse FGS with PROPERTY_SPECIAL_USE_FGS_SUBTYPE in the manifest,
  own low-importance channel, Stop action cancels the run through the controller as a legal persisted
  transition, durable-state sync on every start, service-lifetime 60s refresh — never a WorkManager
  loop) + RunReconcileWorker.kt (the only WorkManager use for runs: ONE one-shot unique-name KEEP job
  at app start; never rescheduled; not expedited — quota-honest) + UI sync after every run action.
  VERIFIED by CI run 52243017906 (android 23m39s: unit suite incl. RunSupervisorTest idempotency/
  reconcile/transition tests + both APKs + signature/alignment; go 1m23s). Device runtime behavior
  (notification appearance, kill/reopen): NOT_RUN — no device pool.
- P14 (part 1): `.github/workflows/stage0-closure.yml` — the AUTHORIZED_BUILD_RELEASE workflow
  (dispatch-only, allowlisted branch, authorization record, CI-identical build/verify pipeline,
  honest device-NOT_RUN record; never publishes/tags/deploys/force-pushes/changes versions) +
  `docs/engineering/RELEASE.md` (portable handoff: clone/submodule/SDK/JDK/signing steps, AUD-001/
  AUD-014 scoping, install/rollback, honest NOT_RUN list).
- P14 (closure): ledger closure with executed evidence (appendix in requirement-ledger.md; 121 VERIFIED /
  1 BLOCKED / 1 OPEN of 123), PROGRESS + final-report rewritten in the §63 format, dispatch-limitation
  recorded (HTTP 422 until the file reaches the default branch), §26 deliverables map
  (docs/engineering/DELIVERABLES.md), workstation DB milestone recorded.

Evidence (all executed):
- Local harness (standalone kotlinc 2.5.0 + JUnit 4.13.2, full suite in one clean build):
  `bash /data/user/0/ai.antigem/files/usr/tmp/opencode/harness/compile-phases.sh` → `OK (93 tests)`, exit 0
  (re-run at closure). Compose/Android-importing files are excluded from the harness by design.
- CI `:app:testDebugUnitTest` + assembleDebug + assembleRelease + apksigner + zipalign + SHA-256 green
  on runs 52210294101, 52230519253, 52238412482 (P12 full), 52243017906 (P13); both APKs retained as
  scoped internal artifacts each run. `gh run watch <id> --exit-status` exit 0 for both P12 and P13 runs.
- Closure audits (commands + outputs in final-report.md): no tags on origin, no publish step executed,
  version.json untouched, build files unchanged since baseline, targetSdk 28 intact, manifest diff =
  engineering service block only, diff scan clean of secrets.

## In progress

None. The closure docs commit's own CI run is green too: run 52248059139
(✓ android 22m14s: full unit suite + both APKs + signature/alignment; ✓ go 1m51s).

## Next pending step

Handoff items (in order):
1. Merge `stage0-closure` into `main` (owner action) — this also activates the dispatchable
   AUTHORIZED_BUILD_RELEASE workflow (GitHub ignores workflow_dispatch on non-default branches;
   dispatch attempt today: HTTP 422, recorded).
2. Owner dispatches "stage0-closure (AUTHORIZED_BUILD_RELEASE)" on the allowlisted ref to produce the
   explicit authorization-record run (identical pipeline to the green ci.yml runs already executed).
3. Attach an authorized ADB device/emulator and run the device matrix (SPEC-0083 lifecycle tests:
   kill/reopen each stage, force-stop honesty, FGS/WorkManager runtime policy; device smoke of the P12
   UI and the P13 notification/Stop behavior). Until then device tests stay NOT_RUN — never PASS.
4. Close SPEC-0120 (OPEN): the remaining mobile-UX clauses — timeline view, run log view, offline-mode
   presentation, engineering rows in settings search.

Resume from: this file, docs/engineering/final-report.md, docs/engineering/requirement-ledger.md
(closure appendix), docs/engineering/RELEASE.md.
