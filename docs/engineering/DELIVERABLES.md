# Deliverables map (spec §26) — `stage0-closure` closure

Each §26 deliverable mapped to where it exists, with honest NOT_RUN where nothing ran.
Modes: `AUTHORIZED_BUILD_RELEASE` only (build/verify, non-force push to `stage0-closure`,
no Play upload / public release / tag; `version.json` untouched — AUD-014).

| Deliverable (§26) | Where it is | Status |
|---|---|---|
| Source | Branch `stage0-closure` on `sensevaultbusiness-cloud/antigem` (per-phase commits P00→P14; range `6451a2c..HEAD`); portable clone/build steps in `docs/engineering/RELEASE.md` | DELIVERED (in-repo) |
| APKs per mode (Debug + Release) | CI artifacts `antigem-debug-apk`, `antigem-release-apk` from green runs 52210294101, 52230519253, 52238412482 (P12), 52243017906 (P13) — `apksigner verify --verbose --print-certs` OK (v2), `zipalign -c -v 4` OK, SHA-256 in job logs, 30-day retention. Release APK = throwaway CI keystore (pipeline proof, NOT a distributable signature — see RELEASE.md for owner-keystore rebuild) | DELIVERED (scoped internal artifacts, never published) |
| Map | `docs/engineering/specification-map.md` (§0–§63 → phases → constraints) | DELIVERED |
| Migrations | `EngineeringStore`: versioned JSON documents with additive schema versions + quarantine-on-mismatch (never erased); app-private `files/engineering/` | DELIVERED (in code; behavior unit-tested in EngineeringStoreTest) |
| Sample config | Sample engineering profile + policy documents are created by the app on first use (DRAFT run, default profile); no external config file format exists by design (app-managed storage) | DELIVERED (app-managed; no separate file to ship) |
| Screenshots | Requires a device/emulator — none attached | NOT_RUN (no device pool; unblocks with an authorized ADB device) |
| Test report | `docs/engineering/final-report.md` (§63 format: commands + exit codes, per-class counts, CI run ids) + `PROGRESS.md` | DELIVERED |
| Artifact metadata | APK paths/sizes/SHA-256 in the CI job logs of the runs above; artifact names + retention in `.github/workflows/ci.yml`; authorization workflow in `.github/workflows/stage0-closure.yml` | DELIVERED (CI job logs are the record) |
| Limitations | `docs/engineering/final-report.md` → "Known defects / residual risk / honest blockers"; `docs/engineering/preflight-P12.md` (local Gradle block); device NOT_RUN list; SPEC-0083 BLOCKED; SPEC-0120 OPEN | DELIVERED |

Device-dependent items stay NOT_RUN until an authorized device/emulator is attached (spec §0.2);
they are never recorded PASS. The dispatchable authorized-build record activates when the owner
merges `stage0-closure` to `main` (HTTP 422 before that — recorded in RELEASE.md).
