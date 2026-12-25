# Model Compatibility Matrix

**Provenance:** contract-derived (spec G-H.4 compatibility state machine, G-H.8
adapter targets). No live runtime, adapter or Claude Code CLI was run in this
environment; **no model below has been downloaded, loaded or certified** in the
Stage 0 closure batches. The states reflect what the (now real) discovery and
download infrastructure can resolve, not any executed verification.

## What is real since the Stage 0 closure batches

- Discovery (`c4e3a5b`): all six source connectors query the real official APIs
  (Hugging Face Hub with Link-cursor pagination and LFS sha256 sizes; ModelScope
  OpenAPI; Unsloth; Ollama identifier-only; GitHub Releases digests; user URL
  import with SSRF validation). A live smoke against Hub/ModelScope/Unsloth
  confirmed real pagination, sizes and hashes before the commit was pushed.
- Downloads (`c4e3a5b` + `ce77810`): both the Go bridge service and the Kotlin
  DownloadManager perform real resumable `.part` downloads with SHA-256
  verification and atomic promote; progress persists across restarts.
- Translation layer (`19c1f0d`): the Claude compatibility proxy
  (`pkg/claude/compat.go` over `pkg/claudecode`) is wired end-to-end and
  contract-tested (Anthropic↔OpenAI translation, per-session loopback auth, live
  SSE) — but has never been pointed at a real model runtime.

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
