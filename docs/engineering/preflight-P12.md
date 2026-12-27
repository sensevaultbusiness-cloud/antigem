# Preflight — P12 (Full UI & Navigation)

Date: 2026-12-27 · Host: this workstation (Linux/arm64)

## git state
```
$ git status
On branch stage0-closure
nothing to commit, working tree clean
```
(HEAD `0e83b0b`, branch `stage0-closure`, up to date with origin/stage0-closure)

## submodules
```
$ git submodule status --recursive
 fdc83ef1f3c70b04a19c04e5acd159609a7e5a1d termux-am (v0.8.1)
 e61a5bec9cb0a4b69476c35d08381a3ab94c6c4d termux-terminal-emulator (heads/master)
```
Both initialized at the pinned revisions (exact pins verified at P00).

## JDK
```
$ echo "JAVA_HOME=$JAVA_HOME"
JAVA_HOME=/data/data/ai.antigem/files/usr/lib/jvm/java-17-openjdk/
$ java -version
openjdk version "21.0.13.1" 2026-11-17
```
`JAVA_HOME` points at a JDK 17 install (gradle wrapper launcher JVM: 17.0.21.1); default `java` on PATH is OpenJDK 21.0.13.1.

## Android SDK
`ANDROID_HOME`/`ANDROID_SDK_ROOT` are unset in the shell; the SDK is at `~/android-sdk`
(`/data/user/0/ai.antigem/files/home/android-sdk`) with `platforms` (android-35/36/37.0/37.1),
`build-tools` (36.0.0/37.0.0), `platform-tools`; `local.properties` contains
`sdk.dir=/data/user/0/ai.antigem/files/home/android-sdk`.

## Go
```
$ go version
go version go1.27.5 android/arm64
```
(declared toolchain 1.26.12; per prior verification "✓" — see ledger header)

## ADB
```
$ adb devices -l
List of devices attached
```
No devices attached → device tests NOT_RUN/BLOCKED.

## Memory
```
$ free -m
              total    used    free  shared  buff/cache  available
Mem:          7398   6215    143     49    1410    1183
```
≈1.2 GB available (earlier reads showed ~2.3 GB). The app needs ~6 GB in-process Kotlin heap for the Gradle build.

## Gradle capability
```
$ ./gradlew help --console=plain
BUILD SUCCESSFUL in 53s
```
(Gradle 9.6.1 wrapper; configuration phase works with the memory-safe global gradle.properties)

## Compile capability (blocker for P12 full)
```
$ timeout 1500 ./gradlew :app:compileDebugKotlin --console=plain
EXIT:124   (killed by timeout after 25 min)
> Task :app:compileDebugKotlin
```
The task did not finish within 25 minutes; no OOM/compile errors were observed in the log
(`/data/user/0/ai.antigem/files/usr/tmp/opencode/p12-compile.log`). The local host cannot
complete the app Kotlin compile (host RAM ≈1.2 GB vs ≈6 GB needed).

## Local pure-Kotlin harness (works)
Full phase suite (13 test classes) via
`/data/user/0/ai.antigem/files/usr/tmp/opencode/harness/compile-phases.sh` → `OK (93 tests)`.
This is how the P00–P11 and the P12 domain slice (SPEC-0095) were verified.

## Conclusion for P12
P12 full (EngineeringScreen.kt + Dashboard, ProjectBinding, RequirementLedger, WorkerStatus,
ModelPolicy, EnvironmentCenter, EvidenceViewer, Approval panels; MainActivity/AppViewMode/
PageOverview/FloatingSwitcherWidget wiring; new localization strings) is BLOCKED on this host:
no local compile of the Android UI (see blocker above). The domain slice (navigation registry
contract, SPEC-0095) is VERIFIED. Do not fake the UI build or APK hashes.
