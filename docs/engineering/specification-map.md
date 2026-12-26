# Engineering Assistant — Specification Map

Compact map of the spec (SHA-256 `46999d8b…d6b56b`): section → purpose → constraints that must survive verbatim →
implementing phase. Full normalized requirements live in `requirement-ledger.md` (SPEC-xxxx). No section is skipped;
duplicate-topic sections cross-link (they are one requirement seen from different angles, never two requirements).

| Sections | Purpose | Non-negotiable constraints preserved | Phase |
|---|---|---|---|
| 0 (0.1–0.2) | Execution contract: modes, device policy | AUTHORIZED_BUILD_RELEASE scope only; evidence honesty; physical-device honesty | P00, P14 |
| 1 (1.1–1.6) | Product intent; Assistant vs Worker Agent vs Provider Model; control/worker planes; delegation; context budget | Assistant outside workers; provider/config stays in-worker; no repo inlining; compact bootstrap; terminology | P02, P06, P07 |
| 2 | Baseline constraints | No pin upgrades; targetSdk 28 untouched | all |
| 3 (3.1–3.9) | Source-audit reuse map | Reuse the five ChatBackends, Go managers, Teams, EGM, AndroidDev, IDE, MCP, SAF, attention — extend, never clone | all |
| 4 | Target architecture | One control plane; workers keep execution | P02 |
| 5 (5.1–5.5) | Project Profile, Instruction Memory, SAF bridge | Spec≠source; persistable URI grants; immutable snapshots; staged safe extraction; least privilege | P02, P03 |
| 6 (6.1–6.5) | Model Policy Memory; same-model failover; credential boundaries | Exact identity; strict same-model default; no silent substitution; no secret extraction | P05 |
| 7 | Provider Guardian | Canonical states; evidence-backed; UNKNOWN honest; no synthetic probes | P05 |
| 8 (8.1–8.4) | WorkerAdapter facade | Typed ops; NOT_SUPPORTED explicit; native-first; per-agent switch semantics; no bypass | P04 |
| 9 (9.1–9.7) | Assistant engine; supervision loop; phase reports; task graph; questions; errors; handoff | Prompt-accepted ≠ complete; independent verification; auto-answer bounded; bounded retries; checkpointed handoff | P06, P07 |
| 10 | Autonomy/approval policy | Always-confirm list; scoped approvals; no hidden always-allow | P08 |
| 11 | MCP capability selection | Read-only index; existing-first; dedup; least privilege | P10, P11 |
| 12 (12.1–12.4) | Phone-first environments; honest matrix; Environment Center UX | Probed runtime claims only; reuse AndroidDev; no weights | P10 |
| 13 | Resource scheduler | Preflight; one heavy job; no auto cache deletion | P10, P13 |
| 14 | Run ledger + Android lifecycle | Transactional durability; FGS typed + bounded WorkManager | P02, P13 |
| 15 | File/workspace safety | Traversal/symlink rejection; stable ids; no conflicting runs | P03, P07 |
| 16 | MCP/tool permissions | Risk classes; unknown ⇒ approval; min-env; audit | P08, P11 |
| 17 | Build/test/artifact pipeline | Verification fields; assembleDebug ≠ proof; COMPLETE gating | P14 |
| 18 | Remote execution | Optional; upload disclosure; no auto-deploy | P10 |
| 19 (19.1–19.2) | UI screens + one-trigger | All eight screens; one primary action | P12 |
| 20 | Data contracts | Serializable versioned models; run-ledger reconstructability | P02 |
| 21 | Integration structure | data/engineering + ui/engineering; no second managers | all |
| 22 | Observability | Structured events; redaction; bounded tails | P12, P13 |
| 23 (23.1–23.9) | Required tests | Every feature family has tests; no false success | per-phase |
| 24 | Execution order | Section 60 is the master sequence | all |
| 25 | Definition of Done | 30 items, evidence-based | P14 |
| 26 | Deliverables | Source, APKs per mode, map, migrations, sample config, screenshots, test report, artifact metadata, limitations | P14 |
| 27/42/64 | Official references | Verify versions at implementation time | per-use |
| 28 (28.1–28.2) | Expanded target; no install-everything | Right capability per phase; staged quality flow | P10 |
| 29 (29.1–29.4) | Pack architecture | Manifest contract; states; READY requires verification; skill layer via existing Skills | P10 |
| 30 (30.1–30.6) | Advanced API engineering | Contract-first; standards pinned; auth pack; no custom crypto | P10 |
| 31 (31.1–31.13) | Pack catalog | Per-domain components; Android reuse; probe-gated support | P10 |
| 32 (32.1–32.5) | MCP catalog expansion | Existing-first; GitHub dedup; default read-only | P10, P11 |
| 33 (33.1–33.5) | Worker intelligence pack | Repo recon; Context7; skill+MCP+CLI recipes; context economy | P10 |
| 34 (A–F) | API end-to-end workflow | Stages with approval-gated release | P10 |
| 35 (35.1–35.4) | Default profile + install UX | Preselected-not-installed; disclosure; sequential resumable | P10 |
| 36 | Integration points | No-duplicate anchors | all |
| 37–39 | Validation matrix; security; acceptance | Probe-gated; scan honesty; supply-chain checks | P10 |
| 40–41 | Rollout order + acceptance | Twelve-step P10 order | P10 |
| 43 (43.1–43.3) | Source provenance; submodule recovery; audit scope | Exact hash; BLOCKED_MISSING_SUBMODULES contract; evidence vocabulary | P00 |
| 44 (44.1–44.3) | Architecture map; real nav points | MainActivity/PageOverview/FloatingSwitcher together; MainScreen.kt excluded | P12 |
| 45 (AUD-001–014) | Atomic audit dispositions | Per-finding required disposition | P00–P14 |
| 46 | Capability parity | No delete-first; one owner; deep-link not copy | all |
| 47 (47.1–47.3) | Plane components + WorkerAdapter contract | Component list; adapter contract; no auto-approve | P02, P04 |
| 48 (48.1–48.6) | Version-specific worker rules | Per-agent honesty; legacy LLM adapter excluded | P04 |
| 49 (49.1–49.3) | Strict model policy + guardian | Identity re-read; PAUSED_MODEL_ROUTE; quota truth | P05 |
| 50 (50.1–50.3) | Intake, SAF, path validation | Independent binding; grants; worker path checks | P03 |
| 51 (51.1–51.3) | Requirement ledger + phase report schema | Immutable ids; evidence levels; versioned envelope | P06 |
| 52 (52.1–52.3) | State machine + one-trigger | State sets; COMPLETED gating; autonomous-answer bounds | P07 |
| 53 (53.1–53.3) | Review-gate fix | Typed outcomes; 12 regression tests | P01 |
| 54 (54.1–54.4) | MCP protocol negotiation | 2026-07-28 behaviors; compat ladder; local bridge rules | P11 |
| 55 (55.1–55.3) | Android lifecycle | FGS not endless worker; idempotent start; API-36 notes | P13 |
| 56 (56.1–56.4) | Capability contract | Verified pack manifest; host routing; API gates | P10 |
| 57 (57.1–57.3) | UI specification | Dashboard states; screens; mobile UX | P12 |
| 58 | Persistence contracts | Nine durable entities; additive migration; no secrets | P02 |
| 59 | Security/trust | Untrusted-content assumption; scoped approvals; redaction | P08 |
| 60 (P00–P14) | Master implementation sequence | Exact order; checkpoints | all |
| 61 | Source-file change map | Files likely to change; new isolated packages | all |
| 62 | Global acceptance (21) | Evidence-based completion | P14 |
| 63 | Final report format | Required fields; no 100% when blocked | P14 |

**Contradictions/notes found during digestion (§1.4.1 step 4):**
1. §2 vs libs.versions.toml: spec says "AGP 9.5.1"; repo pins AGP 9.5.x line — treated as documentation drift, not an upgrade instruction (SPEC-0017). No action without proof.
2. §31.4 AUD note: AndroidDevManager declares android-36 while README/build uses SDK 37 — to be reconciled from source during P10 (SPEC-0057), not "fixed" silently now.
3. §12.2/55.3: target SDK migration is Play-channel-only (AUD-001); out of scope here — recorded, not blocking sideload/CI builds.
4. Two spec files for review behavior exist (Teams docs vs §53): §53 is authoritative and stricter; existing Teams docs remain (documentation update rides with P01 commit message).
