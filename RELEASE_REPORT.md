# AntiGem 2.0.9 — Release Report (CI build)

**Application ID:** `ai.antigem` | **versionName:** 2.0.9 | **versionCode:** 169
**minSdk:** 24 | **targetSdk:** 28 | **compileSdk:** 37 (+ minor 1)
**ABIs:** arm64-v8a, armeabi-v7a (default build)
**Branch:** `stage0-closure`

## Post-cleanup status (2026-12-26) — CI GREEN

The Local AI Hub / ModelHub scope has been removed from the tree (see
`STATUS.md` / `IMPLEMENTATION_MAP.md` for the exact file list). GitHub
Actions was re-enabled on the repository and CI ran the full pipeline on the
post-cleanup HEAD `57cebb8`:

**Run [51911600365](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51911600365)** (workflow_dispatch) — **success**: go ✅ 1m24s · android ✅ 28m52s — Unit tests ✅ · Debug APK ✅ · Release APK ✅ · Verify Debug APK ✅ · Verify Release APK ✅ · Upload Debug APK ✅ · Upload Release APK ✅

| Artifact | Filename | Size | SHA-256 |
|---|---|---|---|
| Debug APK | `antiGem-debug.apk` | 77M | `7a6bbea3b2046a5a7fca84401f6a7b9d00e0ba57dd358645cf479d0e0841361e` |
| Release APK | `antiGem-release.apk` | 22M | `6ddbf5df862e18664e3454120eb89936e159d689a9b98d0a630fe66f7158949d` |

**Uploaded GitHub Actions artifacts (post-cleanup):**

| Artifact name | ID | Zip SHA-256 | APK size (zip) |
|---|---|---|---|
| `antigem-debug-apk` | [17898851838](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51911600365/artifacts/17898851838) | `30f9cfbb28c567b2a15d6177adf747895efebd5c89da4c9733763d4e1ec193d5` | 78,491,887 B |
| `antigem-release-apk` | [17899460006](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51911600365/artifacts/17899460006) | `50271ebd9623f59111f0b8ee36d2992493b14d33f42e234bba83304c82b8a0e1` | 22,143,457 B |

**Signing (from the run's `apksigner --print-certs` output):**

- Debug APK: `V2 Signer: certificate DN: C=US, O=Android, CN=Android Debug`
- Release APK: `V2 Signer: certificate DN: CN=AntiGem CI` — **the CI-only
  throwaway keystore generated at job start**, i.e. still NOT a distributable
  release signature (see the caveat above).
- `zipalign -c -v 4`: "Verification successful" for both APKs.

**Size note:** the APK sizes match the pre-cleanup build at MB granularity
(77M debug / 22M release). This is expected: the removed ~8.5k lines of hub
code were compiled app code, a tiny fraction of APKs dominated by bundled
native runtimes (Go bridge, netcap) and, in debug, uncompressed dex; the
byte-level identity differs (different SHA-256, as it must for a rebuilt tree).

---

## ⚠ Signing caveat — read first

The Release APK produced by CI is signed with a **throwaway keystore generated at
job start** (`CN=AntiGem CI`, alias `antigem`, storepass/keypass `ci-only`). It is
**NOT a distributable release signature**:

- The key is unique to each CI run; APKs signed by two runs cannot upgrade each other.
- No keystore is (or ever will be) committed to this repository.
- A distributable release requires the project owner's own keystore via the
  `ANTIGEM_KEYSTORE` / `ANTIGEM_KEYSTORE_PASSWORD` / `ANTIGEM_KEY_ALIAS` /
  `ANTIGEM_KEY_PASSWORD` environment variables (the build already supports them).

The **Debug APK** is signed with the standard Android debug key (also per-run).

## CI verification steps (commit `3ae4693`)

The android job now runs, on both APKs (paths discovered dynamically because the
build renames outputs via `archivesName.set("antiGem$apkSuffix")` — with the default
CI configuration the files are `antiGem-debug.apk` / `antiGem-release.apk`):

1. `apksigner verify --verbose --print-certs` — v1/v2/v3 scheme check + signer cert.
2. `zipalign -c -v 4` — 4-byte alignment verification.
3. `sha256sum` — printed to the job log (the authoritative checksum for each run's artifact).
4. `actions/upload-artifact@v4` — `antigem-debug-apk` and `antigem-release-apk` (30-day retention).

## Artifacts produced by CI run 51853537922 (commit `1cb9521`) — GREEN (pre-cleanup, superseded by run 51911600365 above)

All steps passed: Unit tests ✅ · Debug APK ✅ · Release APK ✅ · Verify Debug APK ✅ · Verify Release APK ✅ · Upload Debug APK ✅ · Upload Release APK ✅

| Artifact | Filename | Size | SHA-256 |
|---|---|---|---|
| Debug APK | `antiGem-debug.apk` | 77M | `d9c1676fda1044f6eafcfa404328fe34d5ca793dc01e350bb81a2119dd4d8008` |
| Release APK | `antiGem-release.apk` | 22M | `52509b5eb2672c922f04287e38a5ef40888c13ca9d22dbdab18e58ffd0d1316a` |

**Uploaded GitHub Actions artifacts:**

| Artifact name | Download URL | Zip SHA-256 |
|---|---|---|
| `antigem-debug-apk` | [artifact 17876081533](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51853537922/artifacts/17876081533) | `d7369654bcc82e1e618f6db1792a670426e408aa223a91ecb99c5d381cf521e6` |
| `antigem-release-apk` | [artifact 17875273131](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51853537922/artifacts/17875273131) | `7d60f4eeba9af53e4da5c0d0ea5be8ae8ef08233ea8ab4ef0939b0b44fa3cd0b` |

**Verification output (from the CI log):**
- `apksigner verify --verbose --print-certs` passed for both APKs
- `zipalign -c -v 4` confirmed alignment for both APKs
- `sha256sum` printed the checksums above to the job log

The exact SHA-256 values are per-build (each CI run rebuilds from source); the
authoritative value for any given artifact is the one printed by the run that
produced it, in that run's job log.

## Where the artifacts are

- GitHub Actions artifacts of the greenest run: `antigem-debug-apk`, `antigem-release-apk`
  (Actions → the run → Artifacts).
- Local (in-CI only) paths: `app/build/outputs/apk/debug/antiGem-debug.apk`,
  `app/build/outputs/apk/release/antiGem-release.apk`.

## Install / rollback

Install (any build): `adb install -r <apk>` — the CI debug build installs as
`ai.antidev` (non-x86 debug builds rename the applicationId so it can coexist with a
release install); the CI release build installs as `ai.antigem` but will not
upgrade a real release (different signing key). Rollback = uninstall; no data
migration is involved in these builds.

## Status of the distributable release

**Not produced.** Shipping a real 2.0.9-style release needs (a) the owner's release
keystore, (b) the in-app updater's target naming (`AntiGem-v2.0.9<suffix>.apk`
per `APK_SUFFIX`), and (c) a `docs/RELEASE.md` entry. Those are outside the scope of
the Stage 0 closure batches; this report documents the CI artifact path that a future
release run will reuse.
