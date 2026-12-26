# AntiGem 2.0.9 — Stage 0 Closure Status

**Branch:** `stage0-closure` | **Base:** upstream v2.0.9 tag
**Last green CI:** [run 51736598189](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51736598189) (commit `ce77810`)
**Head:** `1cb9521` (CI hardening complete, all steps green)
**Last green CI (full pipeline incl. verify+upload):** [run 51853537922](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51853537922) (commit `1cb9521`)

## Audit Blockers

| # | Blocker | Status |
|---|---|---|
| 1 | Static ~7-model fixture catalog; fake sizes/hashes/dates | **RESOLVED** (Batch 1, `c4e3a5b`): all six source connectors query the real official APIs over an injectable `HttpTransport` (Hugging Face Hub search/details/tree with Link-cursor pagination and real LFS sha256 sizes; ModelScope OpenAPI page_size<=50 with domain-scoped tokens; Unsloth = official `unsloth` org; Ollama = identifier-only with its documented limitation reported honestly; GitHub Releases assets with real sha256 digests; user URL import with SSRF validation). No hardcoded model lists, sizes, hashes or dates remain. |
| 2 | `/api/modelhub/*` served by a no-op memory stub | **RESOLVED** (Batch 1, `c4e3a5b`): the bridge registers `NewRealService` — live sources, per-source errors, resumable Range `.part` downloads, SHA-256 verify, atomic promote, persisted tasks/sources under `<home>/modelhub`, honest not-implemented errors for pairing/runtimes/certification. |
| 3 | Claude Compatibility Proxy unwired | **RESOLVED** (Batch 2, `19c1f0d`): `pkg/claudecode/{proxy,translate,sse,session}` wired into `pkg/claude` — chats on `openai_dialect` providers get a per-session loopback Anthropic↔OpenAI translation proxy with an ephemeral token (Bearer/x-api-key, constant-time); the provider's real key never reaches the CLI or settings files; SSE flushed live per event; bridge mux serves token-addressed `/api/claudecode/*` routes; proxies stop with the session. |
| 4 | No real downloading in Feature G | **RESOLVED** (Batch 1 Go + Batch 2 Kotlin UI): both halves download for real (Range resume, SHA-256 verify, atomic promote). Batch 2 additionally wired the Kotlin download/install path to the Local AI Hub UI (`LocalAiHubController` + `LocalAiHubPanel`) and fixed `AndroidModelHubStore.select()` to `rawQuery` (the old `query(table=SQL)` could never run on-device). |
| 5 | Zero live Claude Code certification | **OPEN** — `not_run`. Requires an installed model runtime + live Claude Code CLI host; no such host is available in the CI sandbox. The compatibility layer (proxy, translation, SSE) is in place and contract-tested, so the pipeline is ready once a runtime exists. |

## Remaining honest gaps (non-blocking)

- Kotlin `AndroidModelHubStore` and the Go `/api/modelhub/*` service are two separate persistence stacks — not yet synced through the bridge API.
- The compat proxy's OpenAI backend is non-streaming: the full answer arrives, then the proxy synthesizes the Anthropic SSE sequence. Token-by-token upstream streaming is a future slice.
- `openai_dialect` is accepted by the bridge provider JSON but the app's provider editor has no toggle for it yet.
- The Release APK produced by CI is signed with a **CI-only throwaway keystore** (`CN=AntiGem CI`, storepass `ci-only`). It is **not a distributable release signature** — shipping a real release requires the project owner's own keystore via the `ANTIGEM_KEYSTORE*` env vars (no keystore is ever committed).

## CI verification (Phase F/G hardening — commit `3ae4693`)

- `apksigner verify --verbose --print-certs` on both the Debug and Release APKs
- `zipalign -c -v 4` on both
- `sha256sum` printed to the job log
- `actions/upload-artifact@v4` for `antigem-debug-apk` and `antigem-release-apk` (30-day retention)
