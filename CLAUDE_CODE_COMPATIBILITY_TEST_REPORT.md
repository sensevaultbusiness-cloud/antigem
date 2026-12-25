# Claude Code Compatibility Test Report

**Provenance:** contract-derived (spec G-H.5 certification pipeline, G-H.10 report
requirements). **No live Claude Code CLI run occurred in this environment.** All
`not_run` rows below are honest: no model runtime is installed on the CI host and
no Claude Code CLI process was pointed at a real model in the Stage 0 closure
batches.

## Infrastructure status (what now exists and is tested)

Since commit `19c1f0d` (Batch 2, CI run
[51731989907](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51731989907),
fixed green in [51736598189](https://github.com/sensevaultbusiness-cloud/antigem/actions/runs/51736598189))
the compatibility layer is wired end-to-end and contract-tested:

- `agy_ide_bridge/pkg/claude/compat.go`: per-session loopback translation proxy —
  Claude Code speaks the Anthropic Messages API to `127.0.0.1:<port>` guarded by an
  ephemeral per-session token (Bearer/x-api-key, constant-time compare); the proxy
  translates to OpenAI Chat Completions for the provider's endpoint and streams the
  answer back as live, flushed Anthropic SSE events.
- The provider's real API key never reaches the CLI process or its settings file
  (per-session 0600 settings file holds only the proxy URL + ephemeral token).
- Bridge mux: `GET /api/claudecode/health`, `GET /api/claudecode/sessions`
  (never lists tokens), `POST /api/claudecode/{token}/v1/messages`.
- Contract tests (7, all green in CI): end-to-end translation + auth (401 without
  token), SSE event sequence (`message_start`…`message_stop`), per-session
  isolation + settings-file cleanup, bridge-mux routes including honest 404 for
  unknown tokens, settings file never contains the provider key.

## Test evidence

| Model | Stage | Result | Pass/fail reason |
|---|---|---|---|
| (contract fixtures only) | Artifact/runtime | not_run | No live runtime was started in this environment |
| (contract fixtures only) | Anthropic protocol | not_run | No live protocol test was executed against a real backend |
| (contract fixtures only) | Real Claude Code CLI | not_run | Live CLI smoke not executed in this environment |

## Redacted logs

- No credentials, API keys or personal data are recorded in this report.
- Logs are redacted by design; no log content is claimed here.

## Known limitations

- Live CLI capture, protocol conformance runs and certification repeats are
  pending execution on a host with a model runtime (llama.cpp / Ollama / vLLM)
  and the Claude Code CLI installed.
- The proxy's OpenAI-side backend is non-streaming: the full answer arrives, then
  the proxy synthesizes the Anthropic SSE sequence (flushed live to the CLI).
  Token-by-token upstream streaming is a future slice.
- `openai_dialect` providers are accepted by the bridge JSON but the app's
  provider editor has no toggle for the flag yet.
