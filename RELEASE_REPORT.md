# AntiGem 2.0.9 — Release Report (CI build)

**Application ID:** `ai.antigem` | **versionName:** 2.0.9 | **versionCode:** 169
**minSdk:** 24 | **targetSdk:** 28 | **compileSdk:** 37 (+ minor 1)
**ABIs:** arm64-v8a, armeabi-v7a (default build)
**Branch:** `stage0-closure`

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

## Artifacts produced by CI run 51853537922 (commit `1cb9521`) — GREEN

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
