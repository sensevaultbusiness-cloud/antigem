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

Evidence (all executed on this host via the standalone kotlinc 2.5.0 + JUnit 4.13.2 harness;
full suite in one clean build): `OK (93 tests)` — plus CI `:app:testDebugUnitTest` green
(tests + both APK builds + signature/alignment verification on runs 52210294101, 52230519253, 52238412482).

## In progress

None.

## Next pending step

P13 — Android foreground lifecycle and recovery: data/engineering/runner/RunForegroundService.kt
(typed specialUse foreground service, own notification channel, Stop action, durable-state sync on
every start, bounded one-shot WorkManager reconcile at app start — no periodic loop, quota-honest),
manifest declaration with PROPERTY_SPECIAL_USE_FGS_SUBTYPE, UI wiring (ensure() after run actions),
and the reconcile worker. Local Gradle is environmentally BLOCKED (docs/engineering/preflight-P12.md);
CI (run ~28 min/push) is the verifier. Then P14 (CI verify.yml/AUTHORIZED_BUILD_RELEASE audit + final
docs + source handoff bundle).

Resume from: this file, docs/engineering/final-report.md, and the CI watcher pattern
(`gh run watch <id> --exit-status --interval 120` in background).
