#!/usr/bin/env bash
# ==============================================================================
# AntiGem full verification (x86_64 host): Go bridge/netcap tests, app unit
# tests, debug APK and release APK builds, then apksigner + zipalign checks.
# Strict fail-fast: any missing tool, test failure, missing APK or failed
# signature/alignment check aborts the script.
# ==============================================================================
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_ROOT"

echo "==> [1/6] Go toolchain"
command -v go >/dev/null || { echo "go not found"; exit 1; }
echo "go: $(go version)"

echo "==> [2/6] Go tests (agy_ide_bridge)"
(cd agy_ide_bridge && go test ./...)

echo "==> [3/6] Go tests (netcap)"
(cd netcap && go test ./...)

echo "==> [4/6] Android env"
if [ -z "${JAVA_HOME:-}" ]; then
  for c in /usr/lib/jvm/* /opt/java/*; do
    if [ -x "$c/bin/java" ]; then JAVA_HOME="$c"; break; fi
  done
fi
export JAVA_HOME
if [ -z "${ANDROID_HOME:-}" ] && [ -n "${ANDROID_SDK_ROOT:-}" ]; then ANDROID_HOME="$ANDROID_SDK_ROOT"; fi
if [ -z "${ANDROID_HOME:-}" ]; then echo "ANDROID_HOME not set; cannot run Gradle"; exit 1; fi
export ANDROID_HOME
if [ -z "${ANDROID_SDK_ROOT:-}" ]; then export ANDROID_SDK_ROOT="$ANDROID_HOME"; fi
echo "JAVA_HOME=$JAVA_HOME ANDROID_HOME=$ANDROID_HOME"

echo "==> [5/6] Gradle unit tests + debug/release APKs"
./gradlew --no-daemon --no-configuration-cache \
  :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease

echo "==> [6/6] APK signature and alignment checks"
command -v apksigner >/dev/null || { echo "apksigner not found"; exit 1; }
command -v zipalign >/dev/null || { echo "zipalign not found"; exit 1; }
mapfile -t APKs < <(find app/build/outputs/apk -name "*.apk" | sort)
if [ "${#APKs[@]}" -eq 0 ]; then
  echo "no APKs found under app/build/outputs/apk"; exit 1
fi
for apk in "${APKs[@]}"; do
  echo "verifying $apk"
  apksigner verify --print-certs "$apk"
  zipalign -c -v 4 "$apk"
done

echo "ALL VERIFICATIONS PASSED"
