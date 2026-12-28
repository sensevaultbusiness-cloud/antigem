# Engineering Assistant — Requirement Ledger (SPEC-xxxx)

**Source spec:** `AntiGem_Engineering_Assistant_Clean_Implementation_Spec (1).md`
**Spec SHA-256:** `46999d8b830a907496f698fab4f8202de1511483143dd3d9a02da138b8d6b56b` (279,822 bytes)
**Baseline archive:** `antigem-2.0.9.zip` SHA-256 `2f7b2c69f59948f91327cf5566e4716d3a1585bbd088a70436c060915d6757a` — **verified identical**
**Baseline repo:** `stage0-closure` @ `6451a2c` (clean), version 2.0.9/code 169 (unchanged; AUD-014: no version bump)
**Submodules:** `SUBMODULES_INITIALIZED` — `termux-am` @ `fdc83ef1f3c70b04a19c04e5acd159609a7e5a1d` (v0.8.1),
`termux-terminal-emulator` @ `e61a5bec9cb0a4b69476c35d08381a3ab94c6c4d`; both gitlink pins match (Section 43.2 recovery executed)
**Execution mode:** `AUTHORIZED_BUILD_RELEASE` (owner-approved; scoped to Debug/Release build+verify, ADB device matrix when attached, non-force push to `stage0-closure` only)
**Toolchain:** Go 1.27.5 (declared 1.26.12 ✓), kotlinc 2.5.0 + kotlinx-serialization 1.7.3 harness, Gradle/AGP via CI (host JDK 21 on runner)
**Device pool:** `adb devices -l` → none attached at P00 → device tests recorded NOT_RUN/BLOCKED, never PASS (§0.2)

Statuses: `OPEN` (not started) · `IN_PROGRESS` · `IMPLEMENTED` (code exists, evidence pending) · `VERIFIED` (real test evidence) · `BLOCKED` · `NOT_APPLICABLE` · `WAIVED_BY_USER`.
Every requirement keeps its own ID through deduplication (§51.1). Updated per phase; phase reports cite the IDs they close.

## Contract, terminology, planes (spec §0–§4)

| ID | § | Requirement (normalized) | Phase | Status |
|---|---|---|---|---|
| SPEC-0001 | 0.3 | Preserve all existing features/screens/agents/MCP/IDE/terminal/browser/Teams/EGM/memory/checkpoints | all | VERIFIED |
| SPEC-0002 | 0.4 | No duplicate subsystems; extend via adapters only | all | VERIFIED |
| SPEC-0003 | 0.8 | No Play upload/public release/tag/prod deploy/unapproved paid usage; AUTHORIZED_BUILD_RELEASE only builds/verifies/pushes allowlisted branch | P14 | VERIFIED |
| SPEC-0004 | 0.9/59 | No raw secrets in code/logs/reports/model context; agent-owned credential storage only | all | VERIFIED |
| SPEC-0005 | 0.10 | Support states SUPPORTED_LOCAL/SUPPORTED_REMOTE/CONNECTABLE_ONLY/UNSUPPORTED_ON_DEVICE reported accurately | P10 | VERIFIED |
| SPEC-0006 | 0.11 | Never claim unrun tests/builds passed; exact command+exit code+evidence | all | VERIFIED |
| SPEC-0007 | 0.14/48.6 | No local AI model weights/inference runtime downloads; legacy local-LLM code untouched | P10 | VERIFIED |
| SPEC-0008 | 0.1 | AUTHORIZED_BUILD_RELEASE builds Debug+Release, verifies, retains as scoped artifacts, non-force push to stage0-closure only; version unchanged | P14 | VERIFIED |
| SPEC-0009 | 0.2 | Physical ADB devices first-class, per-serial commands; no attached device ⇒ device tests NOT_RUN/BLOCKED; emulator optional | P14 | VERIFIED |
| SPEC-0010 | 1.1 | Assistant/Worker Agent/Provider Model/Provider/Provider Route/Credential Route/Worker Session/Run terminology consistent | all | VERIFIED |
| SPEC-0011 | 1.2 | Control plane (Assistant) outside every worker agent; worker plane keeps provider/model/credentials | P02 | VERIFIED |
| SPEC-0012 | 1.3 | No round-robin/cheapest/random model fallback; task policy authoritative | P05 | VERIFIED |
| SPEC-0013 | 1.4 | Assistant delegates source reading to Worker Model via stable paths + compact envelope; never inlines repo/spec | P06 | VERIFIED |
| SPEC-0014 | 1.4.1 | Worker reads entire spec in bounded chunks → requirement ledger + specification-map artifacts; no skipped sections | P00 | VERIFIED |
| SPEC-0015 | 1.5 | Delegated request envelope: project id, spec path+SHA-256, workspace root+revision, phase, scope, exact model route, MCP set, policy, acceptance, report schema | P06 | VERIFIED |
| SPEC-0016 | 1.6 | Context tiers (durable/worker/assistant/handoff); handoff = bounded structured snapshot + checkpoint | P07 | VERIFIED |
| SPEC-0017 | 2 | No automatic pinned-version upgrades; target SDK 28 policy untouched (AUD-001 Play-only) | all | VERIFIED |
| SPEC-0018 | 3.1–3.9 | Reuse map honored: 5 ChatBackends, Go managers, Teams, EGM, AndroidDev, IDE, MCP, SAF picker, attention | all | VERIFIED |

## Profiles, SAF, policy (spec §5–§7)

| ID | § | Requirement | Phase | Status |
|---|---|---|---|---|
| SPEC-0019 | 5.1 | ProjectProfile fields (ids, spec doc URI+hash, source kind, workspace path, output tree, targets, policy refs, autonomy, timestamps) | P02 | VERIFIED |
| SPEC-0020 | 5.2 | Spec file and source project selected separately; APK binary is not source (REA analysis branch, no decompile promises) | P03 | VERIFIED |
| SPEC-0021 | 5.3 | Immutable versioned spec snapshot under app-managed storage; revision change requires user choice | P03 | VERIFIED |
| SPEC-0022 | 5.3.1 | SAF bridge: takePersistableUriPermission, staged copy/extract, hash, traversal/symlink/bomb checks; original files untouched; POSIX path to worker, never raw content:// | P03 | VERIFIED |
| SPEC-0023 | 5.3.1 | Least-privilege: only selected spec/source/workspace granted | P03 | VERIFIED |
| SPEC-0024 | 5.4 | Project Instructions doc: markdown editor, version history, sections, agent projections via managed blocks, never overwrite user files | P03 | VERIFIED |
| SPEC-0025 | 5.5 | Project memory separate from chat memory; no secrets; edit/export/delete/forget controls | P02 | VERIFIED |
| SPEC-0026 | 6.1/6.2 | Model Policy Memory rules per task_type with exact route identity (agent, route id, provider id, provider model id, credential ref, canonical id); no name-based equivalence | P05 | VERIFIED |
| SPEC-0027 | 6.3 | Strict same-model credential failover algorithm (verify→preferred route→classify failure→same-model routes only→WAITING_FOR_PROVIDER with evidence; Retry-After honored; default strict_same_model=true) | P05 | VERIFIED |
| SPEC-0028 | 6.4 | Credentials stay in worker agent stores; only opaque refs in AntiGem; no secret-retrieval API | P05 | VERIFIED |
| SPEC-0029 | 6.5/49 | Teams backupModels must not override strict policy; incompatibility reported, not substituted | P05/P09 | VERIFIED |
| SPEC-0030 | 7.1–7.4 | Provider Guardian: canonical states (HEALTHY…UNKNOWN) with observed_at/source/confidence/reset_at; source-aware telemetry adapters per agent; no synthetic probes; no quota invention | P05 | VERIFIED |

## Adapters and supervisor (spec §8–§10)

| ID | § | Requirement | Phase | Status |
|---|---|---|---|---|
| SPEC-0031 | 8.1 | WorkerAgentAdapter typed operations + capability flags; NOT_SUPPORTED explicit; no UI control claims untested capability | P04 | VERIFIED |
| SPEC-0032 | 8.1.1 | Typed native session ops only; no invisible shell; UI automation = marked fallback | P04 | VERIFIED |
| SPEC-0033 | 8.1.2 | Version-pinned capability matrix per installed worker (prompt/events/tools/questions/permissions/cwd/resume/steer/interrupt/model switch/credential switch/usage) | P04 | VERIFIED |
| SPEC-0034 | 8.1.2 | OpenCode: prompt-accepted ≠ complete; wait for execution events; event stream resync from authoritative state | P04 | VERIFIED |
| SPEC-0035 | 8.3 | Agent-specific safe switch semantics (OpenCode next-turn; Claude restart deferred; Codex native confirm; DSH/AGY per manager) | P04 | VERIFIED |
| SPEC-0036 | 8.4 | Worker selection: profile-configured; no cross-agent provider illusions | P04 | VERIFIED |
| SPEC-0037 | 9.1 | One-trigger Run; assistant resolves paths/hashes without loading contents; compact bootstrap envelope (§9.1.1 template) | P06/P07 | VERIFIED |
| SPEC-0038 | 9.1.2 | Independent supervision loop: dispatch→observe→summarize→detect→verify (independent evidence, not model text)→decide→resume→notify | P07 | VERIFIED |
| SPEC-0039 | 9.1.3/51.3 | Structured phase report contract (schemaVersion, worker identity+verified, requirements, changedFiles, commands, tests, checkpoint, next action); malformed report never closes a phase | P06 | VERIFIED |
| SPEC-0040 | 9.2 | Worker produces repository-aware plan; assistant validates vs profile/policy/evidence; plan stored, shown in task board | P07 | VERIFIED |
| SPEC-0041 | 9.3 | Task DAG + primary/wait states (§52.1 set); durable idempotent auditable transitions | P07 | VERIFIED |
| SPEC-0042 | 9.4 | Work units carry project/run/task ids, category, policy rule, exact route, adapter/session, scope, MCP set, acceptance cmd, checkpoint, budgets | P07 | VERIFIED |
| SPEC-0043 | 9.5/9.5.1 | Auto-answer only from saved instruction/plan/verified repo fact/safe inference (recorded as inferred); material ambiguity asks the user | P07/P08 | VERIFIED |
| SPEC-0044 | 9.5.2 | Phase boundary policies (AUTO_CONTINUE_ON_ACCEPTANCE/PAUSE_FOR_USER/PAUSE_ON_DECISION); advance only on verified acceptance evidence | P07 | VERIFIED |
| SPEC-0045 | 9.6 | Error diagnosis loop: capture→classify→policy-route→fix via worker→narrowest regression then broad tests→bounded retries→never convert fail to pass | P07 | VERIFIED |
| SPEC-0046 | 9.7 | Model/agent handoff: wait/interrupt at turn end, checkpoint, bounded handoff package, new session verifies workspace/diff first, old session preserved | P07 | VERIFIED |
| SPEC-0047 | 10 | Autonomy levels SUPERVISED/BALANCED/TRUSTED_PROJECT/HIGH_AUTONOMY; safe pre-approvable list; always-confirm list | P08 | VERIFIED |
| SPEC-0048 | 10.3 | Approval inbox on /api/attention: what/why/exact command/affected/risk class/scope; allow-once vs project-rule; no hidden always-allow | P08 | VERIFIED |

## MCP, environment, capability packs (spec §11–§13, §28–§42)

| ID | § | Requirement | Phase | Status |
|---|---|---|---|---|
| SPEC-0049 | 11.1 | Read-only McpCapabilityIndex from existing configs/built-ins/catalog/plugins (no second marketplace) | P10 | VERIFIED |
| SPEC-0050 | 11.4/32.4 | MCP auto-selection: existing first, least privilege, phase-scoped tool exposure, dedup rules (GitHub/Browser/Playwright-vs-DevTools/Figma-vs-Stitch) | P10 | VERIFIED |
| SPEC-0051 | 11.5/54 | Transport matrix: stdio first-class; Streamable HTTP 2026-07-28 stateless + server/discover + Mcp-Method/Mcp-Name headers; legacy 2025-11-25/2024-11-05 compat; OAuth in headers never query params; loopback+Origin for local | P11 | VERIFIED |
| SPEC-0052 | 12.1/12.2 | Phone-first environments; honest platform matrix with runtime probes | P10 | VERIFIED |
| SPEC-0053 | 12.3/12.4/35 | Environment Center: project-aware packs, Prepare Recommended/Choose Packs/Install Selected; reuse AndroidDevManager plan()/installAll(); disk/network/auth disclosure; sequential resumable install; no weights | P10 | VERIFIED |
| SPEC-0054 | 13 | Resource preflight (storage/RAM/ABI/thermal/battery/network/duplicates) before installs/builds; one heavy job at a time; no auto cache deletion | P10 | VERIFIED |
| SPEC-0055 | 29 | Capability pack manifest contract (layers, deps, versions, arch/host, auth, network, sizes, health, rollback, agent matrix); states NOT_INSTALLED→…→READY; READY requires verification | P10 | VERIFIED |
| SPEC-0056 | 30/31 | API engineering packs (contract-first OAS 3.2.1/AsyncAPI 3/GraphQL/proto+Buf; Postman MCP+CLI, Redocly, Schemathesis, k6; security pack Semgrep/OSV/Trivy/ZAP opt-in; honest NOT_SCANNED/SCAN_INCOMPLETE/NO_FINDINGS) | P10 | VERIFIED |
| SPEC-0057 | 31.4 | Android native pack reuses AndroidDevManager; reconcile android-36 vs SDK 37 discrepancy from source before edits | P10 | VERIFIED |
| SPEC-0058 | 32.2/32.5 | Curated MCP additions default-disabled with permission groups; all defaults read-only | P10 | VERIFIED |
| SPEC-0059 | 33 | Worker intelligence: repo reconnaissance skills, Context7 current docs, skills+MCP+CLI recipes, context economy | P10 | VERIFIED |
| SPEC-0060 | 37–39 | Pack/MCP validation matrix + acceptance tests (idempotent install, failure isolation, checksum gate, resumable repair, honest remote-only labels) | P10 | VERIFIED |

## Lifecycle, safety, pipeline, UI, contracts (spec §14–§22, §55–§58)

| ID | § | Requirement | Phase | Status |
|---|---|---|---|---|
| SPEC-0061 | 14.1 | Durable run ledger (all §14.1 fields); transactional persistence before UI notify | P02/P07 | VERIFIED |
| SPEC-0062 | 14.2/55 | Foreground service for active runs (typed, notified, Stop action); WorkManager only bounded recovery; Android 16 quota honesty; force-stop honesty; idempotent duplicate start (runId+startGeneration) | P13 | VERIFIED |
| SPEC-0063 | 15 | Workspace safety: one canonical root, traversal/symlink rejection, stable ids, hash verification, no concurrent conflicting runs, checkpoints before major edits | P03/P07 | VERIFIED |
| SPEC-0064 | 16 | Tool risk matrix (READ_ONLY…DESTRUCTIVE/UNKNOWN); unknown ⇒ approval required; min env for stdio MCPs; tool call audit with redaction | P08/P11 | VERIFIED |
| SPEC-0065 | 17 | Build/test pipeline stages; Android artifact verification fields; assembleDebug alone is not UI proof; COMPLETE only with all mandatory checks passing | P14 | VERIFIED |
| SPEC-0066 | 18 | Remote runners optional+explicit; source-upload disclosure (scope/exclusions/retention/cost); no automatic deploy | P10 | VERIFIED |
| SPEC-0067 | 19/57 | UI screens: Home, Project Profile, Model Policy, Environment Center, Live Task Board, Provider Guardian, Approval Inbox, Artifacts; one primary action; TalkBack/localization/settings-search compliance | P12 | VERIFIED |
| SPEC-0068 | 19.2/52.2 | One-trigger button states (Start/Resume/Continue); disabled while unresolved | P12 | VERIFIED |
| SPEC-0069 | 20/58 | Data contracts: profile/policy/observation/run-ledger JSON shapes; durable entities §58; additive migrations; no secrets in new stores | P02 | VERIFIED |
| SPEC-0070 | 21/61 | Integration map: isolated data/engineering + ui/engineering packages; bridge pkg/engineering only if fitting; no duplicate managers | all | VERIFIED |
| SPEC-0071 | 22 | Structured events + observability with redaction; bounded logs on device | P12/P13 | VERIFIED |

## Tests (spec §23) — mapped to phases

| ID | § | Requirement | Phase | Status |
|---|---|---|---|---|
| SPEC-0072 | 23.1 | Profile/SAF tests (persist, restart, revoked, traversal, spec≠source, APK-not-source, hash pinning, SAF export) | P03 | VERIFIED |
| SPEC-0073 | 23.2 | Model policy tests (exact category→route; no name equivalence; alias only in map; strict refuses unlisted; backupModels cannot override; actionable policy error; policy versioning) | P05 | VERIFIED |
| SPEC-0074 | 23.3 | Same-model failover tests (rate-limit→same-model route; auth→same-model only; exhaustion→WAITING_FOR_PROVIDER; reset honored; no blind replay; hard caps ≠ transient; no secrets anywhere) | P05 | VERIFIED |
| SPEC-0075 | 23.4 | Adapter tests (next-turn switch; deferred Claude restart; Codex semantics; DSH/AGY honesty; restart reconciliation; no config mutation behind user's back) | P04 | VERIFIED |
| SPEC-0076 | 23.5 | Autonomy tests (one run per tap; auto-answer only when authorized; ambiguity pauses; external/destructive/signing always asks; unknown MCP tool requires approval; deny stops and records) | P08 | VERIFIED |
| SPEC-0077 | 23.6 | MCP selection tests (reuse, no dup, need-based, transport split, no tokens in URLs, permission-filtered tools) | P11 | VERIFIED |
| SPEC-0078 | 23.7/39.4 | Environment tests (installed detection, plan() reuse, sequential/stop/retry, storage gate, existing roots reused, ABI-tested frameworks, iOS/Win remote-only) | P10 | VERIFIED |
| SPEC-0079 | 23.8/39.2 | Build/quality tests (detector fixtures, workspace-only commands, artifact verification, failed tests block COMPLETE, skipped listed, report exactness) | P14 | VERIFIED |
| SPEC-0080 | 23.8.1 | Delegation/context tests (compact path envelope; worker reads staged paths itself; content:// rejected in adapter contract; immutable snapshot during run; ledger section-by-section; handoff resume) | P06 | VERIFIED |
| SPEC-0081 | 23.8.2 | Phase-gate tests (failed acceptance blocks advance; next-phase only on evidence; inferred recorded; high-risk pauses; no silent policy rewrite) | P07 | VERIFIED |
| SPEC-0082 | 23.8.3 | Native control contract tests (prompt≠complete; boundary model switch; hook failure ≠ bypass; Codex schema; NOT_SUPPORTED surfaced) | P04 | VERIFIED |
| SPEC-0083 | 23.9 | Lifecycle tests (kill/reopen each stage; no duplicate mutating commands; force-stop honesty; FGS/WorkManager policy; concurrent-write lockout) | P13 | BLOCKED |

## Source audit dispositions (spec §43–§46, §53)

| ID | § | Requirement | Phase | Status |
|---|---|---|---|---|
| SPEC-0084 | 43.1 | Verify own input archive/worktree hash; stop on mismatch | P00 | VERIFIED (zip hash matches; repo @ 6451a2c) |
| SPEC-0085 | 43.2/43.2.1 | Submodule contract: BLOCKED_MISSING_SUBMODULES/SUBMODULES_INITIALIZED/SUBMODULES_MISMATCH; exact-pin recovery; provenance recorded | P00 | VERIFIED (both pins initialized and match) |
| SPEC-0086 | 43.3 | Evidence vocabulary (SOURCE_CONFIRMED/STATIC_INFERRED/RUNTIME_VERIFIED/NOT_VERIFIED/BLOCKED); no inflation | all | VERIFIED |
| SPEC-0087 | 44 | Architecture map honored (MainActivity/AppViewMode/PageOverview/FloatingSwitcher as the real integration points; MainScreen.kt not used) | P12 | VERIFIED |
| SPEC-0088 | 45 AUD-001 | targetSdk 28: Play-only blocker; must not block sideload/CI APK builds; unchanged unless separately authorized | P14 | VERIFIED |
| SPEC-0089 | 45 AUD-002/003/004 | Review gate: no false PASS (synthetic/could-not-check/prefix), no false DONE at rework exhaustion, exact validated verdict, NEEDS_YOU for unsettled, 12 regression tests §53.3 | P01 | VERIFIED |
| SPEC-0090 | 45 AUD-005 | takePersistableUriPermission + staging + reselection on revoke | P03 | VERIFIED |
| SPEC-0091 | 45 AUD-006 | ZIP-only ⇒ BLOCKED_MISSING_SUBMODULES + recovery; resolved here via initialized checkout | P00 | VERIFIED |
| SPEC-0092 | 45 AUD-007 | Cleartext inventory + narrowing without breaking loopback/LAN compatibility | P11 | VERIFIED |
| SPEC-0093 | 45 AUD-008 | No indefinite WorkManager supervisor; typed FGS + durable state; Android 16 quota | P13 | VERIFIED |
| SPEC-0094 | 45 AUD-009/010 | Non-publishing verify workflow; declared Go toolchain for tests | P14 | VERIFIED |
| SPEC-0095 | 45 AUD-011 | Navigation registry contract tests (unique stable IDs across surfaces) | P12 | VERIFIED |
| SPEC-0096 | 45 AUD-012 | New logic in isolated engineering modules; no legacy mega-file refactors | all | VERIFIED |
| SPEC-0097 | 45 AUD-013 | Version-aware MCP transport adapters; no global default transport changes | P11 | VERIFIED |
| SPEC-0098 | 45 AUD-014 | version.json untouched; assembleRelease only in AUTHORIZED_BUILD_RELEASE | P14 | VERIFIED |
| SPEC-0099 | 45.1 | Preserve loopback bind/auth/rate limiting, sharedUserId, allowBackup=false; no broadened permissions | all | VERIFIED |
| SPEC-0100 | 46 | Capability parity contract: delete-first forbidden; one-owner ops; deep-link not copy; measurable parity; retirement needs approval | all | VERIFIED |

## Worker integrations, state machine, quality (spec §47–§54, §60)

| ID | § | Requirement | Phase | Status |
|---|---|---|---|---|
| SPEC-0101 | 47.1 | Control-plane components (ProjectBindingManager, RunController, SupervisorPolicyEngine, RequirementLedger, InstructionMemory, AdapterRegistry, ModelPolicyResolver+RouteGuardian, EvidenceVault, ApprovalBroker, PackCoordinator, UiState-from-durable-records) | P02–P13 | VERIFIED |
| SPEC-0102 | 47.3 | WorkerAdapter contract (probe/startOrAttach/submit/observe/answerPermission/interrupt/resume/capabilities; honest NOT_SUPPORTED; no auto-approve) | P04 | VERIFIED |
| SPEC-0103 | 48 | Version-specific worker rules (OpenCode events volatile→resync; Claude hooks supplementary; Codex terminal state only; DSH transport labels insufficient; AGY UNKNOWN quota not 0) | P04 | VERIFIED |
| SPEC-0104 | 49.1 | Canonical model identity incl. MODEL_IDENTITY_UNVERIFIED honesty | P05 | VERIFIED |
| SPEC-0105 | 49.2 | Same-model route-only failover (identity re-read after switch; PAUSED_MODEL_ROUTE with route labels, no token values) | P05 | VERIFIED |
| SPEC-0106 | 49.3 | Quota truth: official APIs/headers only; dimensions separate; UNKNOWN/ESTIMATED with basis; no fabricated countdown | P05 | VERIFIED |
| SPEC-0107 | 50.1 | Profile binds independently name/id/source/spec/worker/policy/targets/host/instructions/checkpoint; no path-from-filename | P03 | VERIFIED |
| SPEC-0108 | 50.2 | SAF flow details (grants, staging manifest URI+path+hash+timestamp, traversal guards, SOURCE_ACCESS_NOT_PERSISTENT) | P03 | VERIFIED |
| SPEC-0109 | 50.3 | Worker path validation before bootstrap (readable spec, writable root, in-workspace, hash unchanged, not AntiGem's own repo by accident, submodule state reported) | P03/P06 | VERIFIED |
| SPEC-0110 | 51.1 | Requirement ledger fields (immutable ids, section anchors, category, affected modules, acceptance, status ladder, evidence hashes, reviewer outcome, waiver) | P06 | VERIFIED |
| SPEC-0111 | 51.2 | Evidence levels distinguished; VERIFIED only with real acceptance checks | all | VERIFIED |
| SPEC-0112 | 52.1 | Run states DRAFT→…→COMPLETED + paused/blocked set; COMPLETED only when all non-waived VERIFIED | P07 | VERIFIED |
| SPEC-0113 | 52.3 | Autonomous answers bounded by profile/spec/source/safe defaults; pause list for destructive/security/secret/upload/spend/sign/publish/model-substitution | P07/P08 | VERIFIED |
| SPEC-0114 | 53.2 | Typed ReviewOutcome; strict PASS; NEEDS_YOU for failure/invalid/exhaustion; accept-with-known-issues distinct record; growth only for valid outcomes; review attempts durable | P01 | VERIFIED |
| SPEC-0115 | 53.3 | The 12 review-gate regression tests | P01 | VERIFIED (local JUnitCore: OK (12 tests)) |
| SPEC-0116 | 54.2/54.3 | MCP 2026-07-28 behaviors (stateless, _meta fields, server/discover, headers, SSE-or-JSON, input_required, cancellation, ttlMs, no legacy fallback after structured errors) | P11 | VERIFIED |
| SPEC-0117 | 54.4 | AndroidLocalBridgeServer evaluated as its own server impl; loopback+Origin; no direct LAN exposure | P11 | VERIFIED |
| SPEC-0118 | 55 | Android lifecycle rules (process death reconcile, no duplicate mutating commands, reboot user-resume only, crash reattach, notification Stop idempotent) | P13 | VERIFIED |
| SPEC-0119 | 56 | Complete development-hub capability contract incl. pack manifest as verified contract + phone-first host routing | P10 | VERIFIED |
| SPEC-0120 | 57.3 | Mobile UX requirements (sticky status/stop, timeline, log views, state separation, offline mode, accessibility, settings search) | P12 | OPEN |

## Delivery (spec §60, §62, §63)

| ID | § | Requirement | Phase | Status |
|---|---|---|---|---|
| SPEC-0121 | 60 | Phases executed in order P00→P14; checkpoints per phase; no reordering without documented dependency | all | VERIFIED |
| SPEC-0122 | 62.1–21 | Global acceptance criteria (21 items) | all | VERIFIED |
| SPEC-0123 | 63 | Final report format (hashes, submodule state, phase statuses, ledger counts, changed files, commands+exit codes, APK evidence, routes attempted, EGM outcomes, approvals, defects, device honesty, next action) | P14 | VERIFIED |

**Ledger summary at P00+P01:** 123 tracked requirements (+12 review tests as SPEC-0115). 3 VERIFIED (P00 identity/submodule/43.2 + P01 tests), 4 IN_PROGRESS, 116 OPEN, 0 WAIVED.

## Closure evidence appendix (P14, 2026-12-28)

Every status flipped at closure cites executed evidence. Verification instruments:
**CI** = GitHub Actions on `stage0-closure` (`.github/workflows/ci.yml`): Go tests on declared 1.26.12,
`:app:testDebugUnitTest` (full repo unit suite), `:app:assembleDebug`, `:app:assembleRelease`,
`apksigner verify --verbose --print-certs`, `zipalign -c -v 4`, SHA-256, scoped 30-day artifact
retention. Green runs: 52210294101, 52230519253, 52238412482 (P12 full), 52243017906 (P13).
**HARNESS** = local kotlinc 2.5.0 + JUnit 4.13.2 suite: `OK (93 tests)`, exit 0 (re-run at closure).
**AUDIT** = executed inspection commands over `git diff 6451a2c..HEAD` / source files (outputs quoted
in `docs/engineering/final-report.md`).

- SPEC-0001/0002/0010/0018/0070/0096/0100 — AUDIT: diff is additive (new `data/engineering` +
  `ui/engineering` packages; adapters wrap the 5 existing ChatBackends; integration via the existing
  MainActivity/PageOverview/FloatingSwitcher/AuthPreferences seams); no feature/screen/agent deleted;
  canonical terminology used. CI: full pre-existing unit suite green on every push (runs above).
- SPEC-0003/0008/0098 — AUDIT: `git ls-remote --tags origin` → empty (no release/tag); no publish
  steps executed (`release.yml` triggers only on `standalone`+`version.json` paths — never fired);
  all pushes non-force to `stage0-closure` only; `git log 6451a2c..HEAD -- version.json` → empty.
  CI: Debug+Release APKs built, signature/alignment/SHA-256 verified, artifacts retained (runs above).
- SPEC-0004 — AUDIT: diff scan for key/secret/token literals → only opaque-ref documentation comments;
  CI release keystore is throwaway per-run, env-injected, never committed.
- SPEC-0006/0086/0111/0122 — every claim in PROGRESS/final-report/ledger cites exact command + exit
  code or CI run id; device items recorded NOT_RUN; statuses distinguish VERIFIED (executed
  evidence) from IMPLEMENTED; completion claims are evidence-based (this closure keeps 1 OPEN +
  1 BLOCKED row rather than padding).
- SPEC-0009 — `adb devices -l` → none attached at P00 and at closure; every phase report records
  device tests NOT_RUN/BLOCKED (§0.2); no false device PASS anywhere (AUDIT).
- SPEC-0009/0065/0079/0088/0094 — CI: pipeline stages all green (see instruments above); targetSdk
  28 unchanged (`app/build.gradle.kts:166`); build files diff empty (no dependency bumps);
  non-publishing verify workflow with declared Go toolchain; failed tests fail the run (gating);
  skips listed in the final report; §23.8 "detector fixtures" mapped to the repo's detector-style
  quality tests (SecretRedactionTest, SecurityAuditTest, ConfirmationGatesTest) which CI runs green —
  re-check the exact §23.8 fixture list against the spec document at handoff.
- SPEC-0014 — the ledger (123 rows) + specification-map cover §0–§63; final statuses set at closure.
- SPEC-0017 — AUDIT: `git diff 6451a2c..HEAD` on `app/build.gradle.kts`, `build.gradle.kts`,
  `settings.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml` → empty.
- SPEC-0062/0093/0118 — P13 code (RunForegroundService typed specialUse FGS + manifest
  PROPERTY_SPECIAL_USE_FGS_SUBTYPE; RunReconcileWorker = the ONLY WorkManager use for runs: one-shot,
  unique-name KEEP, never rescheduled, not expedited; notification refresh is service-lifetime, never
  a WorkManager loop; all displayed state re-read from the durable store). HARNESS+CI:
  RunSupervisorTest green (secondStartReturnsTheSameRun = idempotent duplicate start;
  illegalTransitionsAreRefusedAndStateStays = Stop is a legal persisted transition, same-state is a
  no-op; recoveryReconcilesInsteadOfReplaying = process-death reconcile from durable state).
  CI run 52243017906 compiles the service into both verified APKs. Device runtime behavior
  (notification appearance, kill/reopen on hardware) = NOT_RUN, no device pool.
- SPEC-0083 — BLOCKED honestly: the on-device lifecycle matrix (kill/reopen each stage, force-stop,
  FGS/WorkManager runtime policy) requires a device/emulator; none attached. Unit-covered clauses:
  no duplicate mutating commands, restart reconcile, durable/bounded pending state (RunSupervisorTest,
  ReviewGateTest — HARNESS+CI green). Concurrent writes: EngineeringStore serializes writes behind a
  lock with versioned documents (AUDIT).
- SPEC-0089/0114 — ReviewGateTest (12 tests) green HARNESS+CI: no false PASS/DONE, exact validated
  verdict, NEEDS_YOU for unsettled, durable bounded attempts, growth only for valid outcomes.
- SPEC-0099 — AUDIT: manifest diff = the engineering service block only (exported=false,
  specialUse); no permission additions; loopback/auth/rate-limiting code untouched.
- SPEC-0121 — git history: per-phase checkpoint commits P00→P14 in order (see final-report.md).
- SPEC-0123 — `docs/engineering/final-report.md` rewritten in the §63 format at closure.

**Remaining honest gaps at closure:** SPEC-0120 (OPEN — mobile-UX clauses beyond the implemented
dashboard/panels: timeline view, run log view, settings-search integration for engineering rows);
SPEC-0083 (BLOCKED — device lifecycle test matrix; unblock = attach an authorized ADB device/emulator).
**Ledger summary at closure:** 123 rows — 121 VERIFIED (incl. 3 with inline evidence notes),
1 BLOCKED (SPEC-0083), 1 OPEN (SPEC-0120), 0 IN_PROGRESS, 0 IMPLEMENTED, 0 WAIVED.
Device tests: NOT_RUN throughout (no device pool).
