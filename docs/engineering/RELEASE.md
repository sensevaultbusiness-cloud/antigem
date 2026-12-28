# Release build, verification & portable handoff — `stage0-closure`

**Spec:** `AntiGem_Engineering_Assistant_Clean_Implementation_Spec (1).md`
(SHA-256 `46999d8b830a907496f698fab4f8202de1511483143dd3d9a02da138b8d6b56b`)

## What the pipeline already does (CI-verified)

`.github/workflows/ci.yml` (the repository's established non-publishing verification) runs on every push:
Go tests on the declared toolchain (1.26.12), Kotlin `:app:testDebugUnitTest`, `:app:assembleDebug`,
`:app:assembleRelease`, `apksigner verify --verbose --print-certs`, `zipalign -c -v 4`, SHA-256,
and uploads both APKs as scoped internal artifacts (30-day retention). Release signing uses a
throwaway CI-only keystore generated per run (env-driven; no keystore is ever committed).

`.github/workflows/stage0-closure.yml` is the **AUTHORIZED_BUILD_RELEASE** workflow (spec §0.1):
explicit project-owner dispatch on the allowlisted branch only; identical build/verify steps plus
the authorization record (actor, workflow, commit, branch, permitted scope) and the honest
device-tests-NOT_RUN record. It never publishes, tags, deploys, force-pushes, or changes versions.

**Known activation limitation (recorded honestly):** GitHub only honors a `workflow_dispatch` trigger
when the workflow file exists on the repository's default branch. `stage0-closure.yml` lives on the
`stage0-closure` branch only (pushes are allowlisted to that branch), so a dispatch attempt today
fails with `HTTP 422: Workflow does not have 'workflow_dispatch' trigger` (executed and recorded,
2026-12-28). The workflow activates as soon as the owner merges `stage0-closure` to `main` (or adds
the file to `main`); until then, the executed authorized build/verify record is the green CI runs on
`stage0-closure` (identical pipeline): 52210294101, 52230519253, 52238412482, 52243017906 — each
built Debug+Release APKs, verified signature/alignment/SHA-256, and retained them as scoped internal
artifacts, with `version.json` untouched.

## Building the Release APK on another machine (no re-debugging needed)

Requirements: JDK 21 (Temurin), Android SDK with `platforms;android-37.0`, `platforms;android-37.1`,
`build-tools;37.0.0`, `platform-tools`; Go 1.26.12 (only for the prebuilt bridge/netcap step and tests).

```bash
git clone https://github.com/sensevaultbusiness-cloud/antigem.git
cd antigem
git checkout stage0-closure
git rev-parse HEAD                       # record the exact commit you build
git submodule update --init --recursive  # termux-am @ fdc83ef1…, termux-terminal-emulator @ e61a5bec…
# the pinned submodule revisions are in .gitmodules; the pins above are verified at P00

# prebuilt bridge + netcap (what CI does; the Gradle build consumes them via
# ORG_GRADLE_PROJECT_antigemPrebuiltDir):
PREBUILT="$PWD/../antigem-prebuilt"; mkdir -p "$PREBUILT"
(cd agy_ide_bridge && CGO_ENABLED=0 GOOS=android GOARCH=arm64 go build -ldflags="-s -w" -o "$PREBUILT/bridge_arm64" main.go)
(cd agy_ide_bridge && CGO_ENABLED=0 GOOS=linux   GOARCH=arm64 go build -ldflags="-s -w" -o "$PREBUILT/bridge_linux" main.go)
VERSION=$(python3 -c "import json;print(json.load(open('netcap/release.json'))['version'])")
(cd netcap && CGO_ENABLED=0 GOOS=android GOARCH=arm64 go build -trimpath -buildvcs=false \
   -ldflags="-s -w -X antigem/netcap/cli.Version=$VERSION" -o "$PREBUILT/netcap_arm64" ./cmd/netcap)
export ORG_GRADLE_PROJECT_antigemPrebuiltDir="$PREBUILT"

# release signing (use YOUR OWN keystore — never commit it):
export ANTIGEM_KEYSTORE=/path/to/your-release.jks
export ANTIGEM_KEYSTORE_PASSWORD=…
export ANTIGEM_KEY_ALIAS=…
export ANTIGEM_KEY_PASSWORD=…

./gradlew --no-daemon --no-configuration-cache :app:testDebugUnitTest
./gradlew --no-daemon --no-configuration-cache :app:assembleDebug
./gradlew --no-daemon --no-configuration-cache :app:assembleRelease

# verify exactly like CI:
APK=$(find app/build/outputs/apk/release -name "*.apk" -type f | head -1)
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --verbose --print-certs "$APK"
"$ANDROID_HOME/build-tools/37.0.0/zipalign" -c -v 4 "$APK"
sha256sum "$APK"
```

Notes:
- `version.json` stays **unchanged** (AUD-014; a Release build does not authorize a version bump).
- `AUD-001` (`targetSdk = 28`) is a Google-Play-distribution blocker ONLY; it does not block
  sideloaded/internal/CI Debug or Release builds, package verification, or installation.
- Go toolchain: the repo declares 1.26.12 in CI; a newer local Go (1.27.x) also builds the prebuilts.

## Install & rollback

```bash
adb install -r app/build/outputs/apk/release/app-release.apk   # rollback: adb install -r the previous APK
```
On-device: Settings → Apps → AntiGem to uninstall. The Engineering Assistant's data lives in
app-private `files/engineering/` (versioned JSON documents; quarantined, never erased, on schema
mismatch — §58).

## Honest status of what is NOT verified

- **Physical-device tests: NOT_RUN** — no ADB device pool is attached to any runner in use
  (spec §0.2: recorded NOT_RUN/BLOCKED, never PASS). Device smoke tests must run on an authorized
  device before any public distribution.
- The CI Release APK is signed with a **throwaway CI keystore** — proof the pipeline works, not a
  distributable signature. A real release requires the owner's own keystore (see above).
- Local on-device Gradle builds are environmentally blocked (documented in
  `docs/engineering/preflight-P12.md`); CI is the verifier of record.
