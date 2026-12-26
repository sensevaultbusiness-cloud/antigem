# Model Compatibility Matrix

**Provenance:** contract-derived (spec G-H.4 compatibility state machine, G-H.8
adapter targets). No live runtime, adapter or Claude Code CLI was run in this
environment; **no model below has ever been downloaded, loaded or certified**.
The states below were always declared-not-proven, and the model-hub scope they
describe has now been **removed from the codebase** (2026-12-26 cleanup) — the
discovery, download, runtime-catalog and certification infrastructure this
matrix referenced no longer exists in the tree.

## Scope change (2026-12-26 cleanup)

The Local AI Hub / Local Model Hub scope (multi-source discovery, resumable
downloads, runtime catalog, per-artifact compatibility manifests and the G-H
certification pipeline) was **removed**; see `STATUS.md` and
`IMPLEMENTATION_MAP.md`. What remains in the tree for model-related
compatibility is the **Claude Compatibility Proxy** (`pkg/claudecode`,
`pkg/claude/compat.go`, `/api/claudecode/*`), which translates between the
Anthropic Messages API and OpenAI-dialect **providers** (Feature A §3.2) — it
is provider infrastructure, not model-hub infrastructure, and is kept.

## What is real and survives the cleanup

- Translation layer (`19c1f0d`): the Claude compatibility proxy
  (`pkg/claude/compat.go` over `pkg/claudecode`) is wired end-to-end and
  contract-tested (Anthropic↔OpenAI translation, per-session loopback auth, live
  SSE) — but has never been pointed at a real model runtime.

## Historical note (pre-cleanup, for provenance)

- Discovery (`c4e3a5b`): all six source connectors once queried the real official
  APIs (Hugging Face Hub with Link-cursor pagination and LFS sha256 sizes;
  ModelScope OpenAPI; Unsloth; Ollama identifier-only; GitHub Releases digests;
  user URL import with SSRF validation). A live smoke against Hub/ModelScope/
  Unsloth confirmed real pagination, sizes and hashes before that commit was
  pushed. The code was removed in the 2026-12-26 cleanup.
- Downloads (`c4e3a5b` + `ce77810`): real resumable `.part` downloads with
  SHA-256 verification and atomic promote once existed on both the Go and
  Kotlin sides. The code was removed in the 2026-12-26 cleanup.

## Matrix (unchanged states — no live run)

| Model | Source | Runtime | Adapter | Protocol route | Tool calling | Streaming | Vision | Reasoning | Parallel tools | State |
|---|---|---|---|---|---|---|---|---|---|---|
| GLM 4.5 | ModelScope | llama.cpp (GGUF) | llama.cpp | native /v1/messages | adapter-assisted (structured parser) | yes | no | no | no | DOWNLOADABLE |
| Llama 3.2 3B | Hugging Face Hub | llama.cpp (GGUF) | llama.cpp | native /v1/messages | adapter-assisted (structured parser) | yes | no | no | no | DOWNLOADABLE |
| Qwen 2.5 7B | Hugging Face Hub | Ollama | Ollama | native /v1/messages | adapter-assisted | yes | no | no | no | DOWNLOADABLE |
| DeepSeek R1 Distill Qwen | Unsloth | vLLM | vLLM | translated to OpenAI dialect | adapter-assisted (model-specific parser) | yes | no | no | no | DOWNLOADABLE |
| Chat-only GGUF (no template) | User-added | llama.cpp | llama.cpp | none | unavailable | no | no | no | no | CHAT_ONLY |
| LiteRT-LM chat-only model | LiteRT-LM | LiteRT-LM | LiteRT-LM | none | unavailable | no | no | no | no | CHAT_ONLY |

State machine (spec G-H.4): DISCOVERED, DOWNLOADABLE, DOWNLOADED, INTEGRITY_VERIFIED,
RUNTIME_LOADABLE, HARDWARE_FIT, ANTHROPIC_API_COMPATIBLE, CLAUDE_CODE_BASIC,
CLAUDE_CODE_AGENT, CLAUDE_CODE_CERTIFIED, CHAT_ONLY, INCOMPATIBLE,
GATED_OR_LICENSE_RESTRICTED.

Only CLAUDE_CODE_CERTIFIED may show the primary "Claude Code Ready" badge. **No model
is in that state**: the mandatory certification pipeline (G-H.5) has not been executed
against any real runtime — see `CLAUDE_CODE_COMPATIBILITY_TEST_REPORT.md` (`not_run`).
