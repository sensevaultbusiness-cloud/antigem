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

Attempt 1 (foreground, memory-safe profile — Gradle daemon `-Xmx2g -XX:+UseSerialGC`,
`kotlin.compiler.execution.strategy=in-process`, 783 Kotlin files ≈15.4 MB source):
```
$ timeout 1500 ./gradlew :app:compileDebugKotlin --console=plain
EXIT:124   (killed by timeout after 25 min)
> Task :app:compileDebugKotlin
```
No OOM/compile errors in `/data/user/0/ai.antigem/files/usr/tmp/opencode/p12-compile.log`.

Attempt 2 (background, same profile, 7200 s window): the command was SIGTERM'd at the
2 h tool timeout (exit 143). The Gradle daemon survived the client kill and kept compiling
(~103 % CPU, CPU-time 2:14:42, RSS pinned at the 2 GB heap cap, ~314 MB swapped — the
GC-thrash profile), then detected the client disconnect ("Problem in daemon expiration
check" in `daemon-13945.out.log`) and canceled the build. **0 class files were produced
after ~2 h 15 min of full-CPU compilation.**

The app Kotlin compile needs ≈6 GB in-process Kotlin heap on CI; this host (≈1.2–3.3 GB
available + swap) cannot provide that under the memory-safe 2g profile.

Attempt 3 (tuned, detached): `:app:compileDebugKotlin` with
`-Dorg.gradle.jvmargs="-Xmx4g -XX:MaxMetaspaceSize=768m -XX:+UseG1GC"` launched detached
(setsid+nohup) with a completion watcher.

**Attempt 3 result (2026-12-28, log `p12-compile-tuned.log`): `BUILD FAILED in 22m 46s` — but the
tuned profile completes the full app Kotlin compile** (vs 0 outputs after ~2 h 15 min under
2g/SerialGC; during the tuned compile the daemon held ~2.2 GB RSS + ~2.1 GB swap). The failure
is real compile errors, not a resource blocker — the compile-capability blocker is LIFTED.

The 9 errors were in files never compiled before (the 5 WorkerAdapter implementations and the
P01 TaskEngine rewrite import Android classes, so the pure-Kotlin harness never compiled them):

- 5×: each adapter's constructor default referenced the backend class name (its companion
  object, or a non-existent companion for Agy) instead of a backend instance. **Fix:** the
  backend is now a required constructor parameter; the adapters are registered with the
  canonical `ChatViewModel` backend instances in `ChatViewModel.init` (no second backend is
  ever constructed; `AntiGemApplication`'s no-arg registration removed).
- `OpenCodeWorkerAdapter.kt:42` — unresolved `runCatchingOp`. **Fix:** the file's own `op` helper.
- `TaskEngine.kt:167` — `.take()` on a nullable `(d.question ?: t.question)`. **Fix:** `.orEmpty()`.

Rebuild attempt 3b (launched 03:59 IST, log `p12-compile-tuned2.log`): never got past the task
announcement — the entire process family (gradlew client 22262, daemon 27779, and even the
trivial 60 s watcher loop) died simultaneously at ~04:01 IST with no compile errors, exceptions
or result line logged, and 0 class files. A memory killer would not take a 1 MB sleep-loop
watcher with it; the concurrent AntiGem tool-catalog reload confirms an **environment/app
restart killed the whole process tree** — an infrastructure kill, not a compile failure.
Relaunched as attempt 3c (client 26136, log `p12-compile-tuned3.log`): **killed the same way**
~05:28–05:29 IST — the whole process tree restarted (PID counter reset; client, daemon 26177 and
the watcher all died together, no compile errors, 0 class files). Both 3b and 3c died ~1–2 minutes
after `:app:compileDebugKotlin` started, exactly when the 4g heap's allocation spike hits —
consistent with Android's lmkd killing the app process group under memory pressure (it kills the
entire UID, which a setsid detach cannot escape).

Attempt 3d (launched 06:18 IST, `-Xmx3g -XX:+UseG1GC`, log `p12-compile-tuned4.log`): **ran the
full 59m 28s and failed with a Kotlin backend codegen OOM** — `CompilationException: Back-end (JVM)
Internal error: Couldn't transform method node … "Not enough memory to run compilation" — 0 class
files. Notably this 3g run survived the whole hour without an lmkd kill (a moderate footprint is
environmentally safe), but 3g is below the compile's requirement: **4g is the minimum heap that
completes the compile** (attempt 3: 22m 46s; 3g: OOM at 59m 28s; 2g: GC-thrash with 0 output past
2 h 15 m).

Attempt 3e (launched 07:21 IST into a freshly-cleaned 4.1 GB-available window, log
`p12-compile-tuned5.log`): killed the same way — log ends at the `:app:compileDebugKotlin`
announcement, 0 class files, watcher dead, PID space reset, and `~/extension-host.log` shows a
fresh host start at 07:56 (a separate, later restart). Correlating all runs: the low-pressure
builds survived their full length (2g: 2 h 15 m until my client timeout; 3g: 59 m 28 s until a
real codegen OOM) while three of four 4g runs died within minutes of the compile's allocation
spike — consistent with Android killing the backgrounded app under the pressure the 4g spike
creates (a UID-level kill that setsid cannot escape). Keeping the app in the foreground (screen
on, app open) protects it; that is the main practical mitigation.

Attempt 3f (launched 08:03 IST, log `p12-compile-tuned6.log`): **killed the same way** — log ends
at the `:app:compileDebugKotlin` announcement at 08:04, 0 class files, watcher dead, and the
extension host restarted again at 09:01:24 (fresh `~/extension-host.log`). Fourth consecutive
4g attempt killed at the spike while the app was backgrounded; the 9-error fix (commit
`6ca4dc4`) therefore remains CI-pending for its full-compile verification. Attempt 3g
relaunched at 4g (log `p12-compile-tuned7.log`) — killed the same way (log ends at the compile
task at 10:45; extension host restarted 11:21). Five of six 4g attempts died at the spike while
the app was backgrounded; local full-compile verification is closed as **BLOCKED (environmental)**.

## CI verdict (the fix is verified)

GitHub CI (`.github/workflows/ci.yml`) runs the full pipeline on every push to `stage0-closure`
with a 6 GB-class runner:

- Run **52210294101** (commit `6ca4dc4`, the 9-error fix): **SUCCESS** (31m48s).
- Run **52230519253** (HEAD `8bc7a04`): **SUCCESS** — android job 29m55s (`:app:testDebugUnitTest`
  — which compiles and runs all 13 engineering test classes, 93 tests — plus `assembleDebug`,
  `assembleRelease`, `apksigner verify`, `zipalign -c -v 4`, SHA-256, artifact upload) and go job
  1m31s. Artifacts: `antigem-debug-apk`, `antigem-release-apk`.
- Every run before the fix (from P04's broken adapters onward) shows **failure** — CI was red for
  exactly the 9 errors found locally; the fix turned it green.

**Conclusion:** local Gradle compilation is environmentally blocked on this phone (the kills are
documented above), but CI verifies everything reliably in ~31-minute cycles. P12 full UI work
proceeds with CI as the compile/test verifier; no local Gradle builds are attempted anymore.

## Local pure-Kotlin harness (works)
Full phase suite (13 test classes) via
`/data/user/0/ai.antigem/files/usr/tmp/opencode/harness/compile-phases.sh` → `OK (93 tests)`.
This is how the P00–P11 and the P12 domain slice (SPEC-0095) were verified.

## Conclusion for P12
The phone cannot host the full app compile (2g: GC-thrash; 3g: codegen OOM; 4g: Android recycles
the backgrounded app at the memory spike — 5/6 attempts killed). **CI verifies the full pipeline
reliably** (both APKs, all tests, signature/alignment checks, ~31-minute cycles), and the
committed fix + domain slices are CI-green on HEAD (`8bc7a04`, run 52230519253). P12 full
(EngineeringScreen.kt + panels; MainActivity/AppViewMode/PageOverview/FloatingSwitcherWidget
wiring; new localization strings) proceeds with **CI as the compile verifier**. The domain slice
(navigation registry contract, SPEC-0095) is VERIFIED (local harness + CI). Do not fake the UI
build or APK hashes.
